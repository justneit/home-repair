package com.homerepair.servicerequest.event;

import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.user.entity.User;
import java.time.Instant;

/**
 * Published synchronously inside the cancelling transaction, while the request row is locked.
 * Dependent modules (e.g. quotations) close their open records in the same transaction.
 */
public record ServiceRequestCancelled(ServiceRequest request, User actor, Instant at) {}
