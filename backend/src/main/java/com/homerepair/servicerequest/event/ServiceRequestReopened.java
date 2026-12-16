package com.homerepair.servicerequest.event;

import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.user.entity.User;
import java.time.Instant;

/**
 * Published synchronously inside the reopening transaction, while the request row is locked. The
 * quotation module closes the previously accepted quotation ({@code BOOKING_CANCELLED}).
 *
 * @param previousQuotationId the quotation that was accepted before the worker cancelled
 */
public record ServiceRequestReopened(
    ServiceRequest request, Long previousQuotationId, User actor, Instant at) {}
