package com.homerepair.quotation.event;

import com.homerepair.quotation.entity.Quotation;
import com.homerepair.user.entity.User;
import java.time.Instant;

/**
 * Published synchronously inside the accepting transaction, after the quotation was frozen and the
 * worker assigned, while the request and worker profile rows are locked. The booking module creates
 * the booking in the same transaction; if that fails (e.g. a schedule conflict) the acceptance is
 * rolled back as a whole.
 */
public record QuotationAccepted(Quotation quotation, User actor, Instant at) {}
