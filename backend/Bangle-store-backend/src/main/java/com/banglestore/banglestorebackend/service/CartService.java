package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.request.CartItemQuantityRequest;
import com.banglestore.banglestorebackend.dto.request.CartItemRequest;
import com.banglestore.banglestorebackend.dto.response.CartItemResponse;
import com.banglestore.banglestorebackend.dto.response.CartResponse;
import com.banglestore.banglestorebackend.entity.Cart;
import com.banglestore.banglestorebackend.entity.CartItem;
import com.banglestore.banglestorebackend.entity.Customer;
import com.banglestore.banglestorebackend.entity.Product;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.CartItemRepository;
import com.banglestore.banglestorebackend.repository.CartRepository;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import com.banglestore.banglestorebackend.repository.ProductRepository;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import com.banglestore.banglestorebackend.util.InputValidator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;

@Service
public class CartService {

    public static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("1999.00");
    public static final BigDecimal STANDARD_DELIVERY_FEE = new BigDecimal("99.00");

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final ActorContextHelper actorContextHelper;

    public CartService(
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            CustomerRepository customerRepository,
            ActorContextHelper actorContextHelper
    ) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.actorContextHelper = actorContextHelper;
    }

    @Transactional
    public CartResponse getOrCreateCart(String customerId, String rawGuestToken) {
        if (customerId == null) {
            // Avoid inserting empty carts rows on unauthenticated GET requests.
            Cart existing = findExistingGuestCart(rawGuestToken);
            if (existing == null) {
                return emptyCartResponse();
            }
            return buildResponse(existing, rawGuestToken);
        }
        ResolvedCart resolved = resolveOrCreateCart(customerId, rawGuestToken);
        return buildResponse(resolved.cart(), resolved.issuedGuestToken());
    }

    @Transactional
    public CartResponse addItem(String customerId, String rawGuestToken, CartItemRequest request) {
        Product product = productRepository.findByIdAndStatus(request.productId(), "ACTIVE")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "This bangle design is unavailable."));
        if (product.getStockQuantity() < request.quantity()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Requested quantity exceeds available stock.");
        }

        ResolvedCart resolved = resolveOrCreateCart(customerId, rawGuestToken);
        Cart cart = resolved.cart();

        CartItem item = cartItemRepository.findByCartIdAndProductId(cart.getId(), product.getId()).orElse(null);
        if (item == null) {
            item = new CartItem();
            item.setId(IdGenerator.nextId("CIT"));
            item.setCart(cart);
            item.setProduct(product);
            item.setQuantity(request.quantity());
            item.setStatus("ACTIVE");
        } else {
            int nextQty = "ACTIVE".equals(item.getStatus()) ? item.getQuantity() + request.quantity() : request.quantity();
            if (nextQty > 20 || nextQty > product.getStockQuantity()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Requested quantity exceeds available stock or cart limit (20).");
            }
            item.setQuantity(nextQty);
            item.setStatus("ACTIVE");
        }
        cartItemRepository.save(item);
        return buildResponse(cart, resolved.issuedGuestToken());
    }

    @Transactional
    public CartResponse updateQuantity(String customerId, String rawGuestToken, String itemId, CartItemQuantityRequest request) {
        Cart cart = findExistingCart(customerId, rawGuestToken);
        if (cart == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Cart item not found.");
        }
        setCartActor(customerId);

        CartItem item = cartItemRepository.findByIdAndCartIdAndStatus(itemId, cart.getId(), "ACTIVE")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart item not found."));

        if (!"ACTIVE".equals(item.getProduct().getStatus()) || item.getProduct().getStockQuantity() < request.quantity()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Requested quantity is not available in stock.");
        }
        item.setQuantity(request.quantity());
        cartItemRepository.save(item);
        return buildResponse(cart, customerId == null ? rawGuestToken : null);
    }

    @Transactional
    public CartResponse removeItem(String customerId, String rawGuestToken, String itemId) {
        Cart cart = findExistingCart(customerId, rawGuestToken);
        if (cart == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Cart item not found.");
        }
        setCartActor(customerId);

        CartItem item = cartItemRepository.findByIdAndCartIdAndStatus(itemId, cart.getId(), "ACTIVE")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cart item not found."));

        // Soft delete per DB contract
        item.setStatus("DELETED");
        cartItemRepository.save(item);
        return buildResponse(cart, customerId == null ? rawGuestToken : null);
    }

    @Transactional
    public CartResponse mergeGuestCart(String customerId, String rawGuestToken) {
        ResolvedCart customerResolved = resolveOrCreateCart(customerId, null);
        if (!InputValidator.isValidGuestToken(rawGuestToken)) {
            return buildResponse(customerResolved.cart(), null);
        }

        String hash = sha256Hex(rawGuestToken);
        cartRepository.findByGuestTokenHashAndStatus(hash, "ACTIVE").ifPresent(guestCart -> {
            List<CartItem> guestItems = cartItemRepository.findActiveByCartId(guestCart.getId());
            for (CartItem gi : guestItems) {
                Product product = gi.getProduct();
                if (!"ACTIVE".equals(product.getStatus()) || product.getStockQuantity() <= 0) {
                    continue;
                }
                CartItem target = cartItemRepository.findByCartIdAndProductId(
                        customerResolved.cart().getId(), product.getId()).orElse(null);

                int baseQty = (target != null && "ACTIVE".equals(target.getStatus())) ? target.getQuantity() : 0;
                int boundedQty = Math.min(baseQty + gi.getQuantity(), Math.min(20, product.getStockQuantity()));

                if (target == null) {
                    target = new CartItem();
                    target.setId(IdGenerator.nextId("CIT"));
                    target.setCart(customerResolved.cart());
                    target.setProduct(product);
                }
                target.setQuantity(boundedQty);
                target.setStatus("ACTIVE");
                cartItemRepository.save(target);

                gi.setStatus("DELETED");
                cartItemRepository.save(gi);
            }
            guestCart.setStatus("CONVERTED");
            cartRepository.save(guestCart);
        });

        return buildResponse(customerResolved.cart(), null);
    }

    public Cart getActiveCustomerCart(String customerId) {
        return cartRepository.findByCustomerIdAndStatus(customerId, "ACTIVE").orElse(null);
    }

    public List<CartItem> getActiveCartItems(String cartId) {
        return cartItemRepository.findActiveByCartId(cartId);
    }

    public CartResponse buildResponse(Cart cart, String guestToken) {
        List<CartItem> activeItems = cartItemRepository.findActiveByCartId(cart.getId());
        List<CartItemResponse> itemDtos = activeItems.stream()
                .filter(ci -> "ACTIVE".equals(ci.getProduct().getStatus()))
                .map(ci -> {
                    Product p = ci.getProduct();
                    BigDecimal lineTotal = p.getPrice()
                            .multiply(BigDecimal.valueOf(ci.getQuantity()))
                            .setScale(2, RoundingMode.HALF_UP);
                    String primaryImage = (p.getImages() != null && !p.getImages().isEmpty())
                            ? "/api/v1/products/images/" + p.getImages().get(0)
                            : null;
                    return new CartItemResponse(
                            ci.getId(),
                            p.getId(),
                            p.getName(),
                            p.getCategory(),
                            p.getPrice(),
                            ci.getQuantity(),
                            lineTotal,
                            p.getStockQuantity(),
                            primaryImage
                    );
                })
                .toList();

        int totalItems = itemDtos.stream().mapToInt(CartItemResponse::quantity).sum();
        BigDecimal subtotal = itemDtos.stream()
                .map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal deliveryFee = subtotal.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : (subtotal.compareTo(FREE_DELIVERY_THRESHOLD) >= 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : STANDARD_DELIVERY_FEE);
        BigDecimal discount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(deliveryFee).subtract(discount).setScale(2, RoundingMode.HALF_UP);

        return new CartResponse(cart.getId(), guestToken, itemDtos, totalItems, subtotal, deliveryFee, discount, total);
    }

    private ResolvedCart resolveOrCreateCart(String customerId, String rawGuestToken) {
        if (customerId != null) {
            actorContextHelper.setActor("CUSTOMER", customerId);
            Cart cart = cartRepository.findByCustomerIdAndStatus(customerId, "ACTIVE")
                    .orElseGet(() -> {
                        Customer customer = customerRepository.findById(customerId)
                                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found."));
                        Cart created = new Cart();
                        created.setId(IdGenerator.nextId("CRT"));
                        created.setCustomer(customer);
                        created.setStatus("ACTIVE");
                        return cartRepository.save(created);
                    });
            return new ResolvedCart(cart, null);
        }

        actorContextHelper.setActor("SYSTEM", null);
        if (InputValidator.isValidGuestToken(rawGuestToken)) {
            String tokenHash = sha256Hex(rawGuestToken);
            Cart existing = cartRepository.findByGuestTokenHashAndStatus(tokenHash, "ACTIVE").orElse(null);
            if (existing != null) {
                return new ResolvedCart(existing, rawGuestToken);
            }
            return new ResolvedCart(createGuestCart(tokenHash), rawGuestToken);
        }

        String newToken = IdGenerator.nextGuestCartToken();
        return new ResolvedCart(createGuestCart(sha256Hex(newToken)), newToken);
    }

    private Cart findExistingGuestCart(String rawGuestToken) {
        if (!InputValidator.isValidGuestToken(rawGuestToken)) {
            return null;
        }
        return cartRepository.findByGuestTokenHashAndStatus(sha256Hex(rawGuestToken), "ACTIVE").orElse(null);
    }

    private Cart findExistingCart(String customerId, String rawGuestToken) {
        if (customerId != null) {
            return cartRepository.findByCustomerIdAndStatus(customerId, "ACTIVE").orElse(null);
        }
        return findExistingGuestCart(rawGuestToken);
    }

    private void setCartActor(String customerId) {
        if (customerId != null) {
            actorContextHelper.setActor("CUSTOMER", customerId);
        } else {
            actorContextHelper.setActor("SYSTEM", null);
        }
    }

    private CartResponse emptyCartResponse() {
        BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return new CartResponse(null, null, List.of(), 0, zero, zero, zero, zero);
    }

    private Cart createGuestCart(String tokenHash) {
        Cart cart = new Cart();
        cart.setId(IdGenerator.nextId("CRT"));
        cart.setGuestTokenHash(tokenHash);
        cart.setStatus("ACTIVE");
        cart.setExpiresAt(OffsetDateTime.now().plusDays(14));
        return cartRepository.save(cart);
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private record ResolvedCart(Cart cart, String issuedGuestToken) {
    }
}
