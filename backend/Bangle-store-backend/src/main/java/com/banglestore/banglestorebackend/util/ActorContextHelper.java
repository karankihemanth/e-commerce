package com.banglestore.banglestorebackend.util;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

@Component
public class ActorContextHelper {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Sets PostgreSQL transaction-local actor metadata consumed by
     * banglestore.set_row_metadata() and banglestore.write_audit_log().
     */
    public void setActor(String actorType, String actorId) {
        String safeType = ("ADMIN".equals(actorType) || "CUSTOMER".equals(actorType)) ? actorType : "SYSTEM";
        String safeId = actorId == null ? "" : actorId;
        entityManager.createNativeQuery("SELECT set_config('app.actor_type', :actorType, true), set_config('app.actor_id', :actorId, true)")
                .setParameter("actorType", safeType)
                .setParameter("actorId", safeId)
                .getSingleResult();
    }
}
