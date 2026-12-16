package com.homerepair.quotation.service;

import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.servicerequest.event.ServiceRequestReopened;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Closes the previously accepted quotation of a reopened request, in the reopening transaction. */
@Component
class QuotationReopenListener {

  private final QuotationRepository quotations;

  QuotationReopenListener(QuotationRepository quotations) {
    this.quotations = quotations;
  }

  @EventListener
  void onReopened(ServiceRequestReopened event) {
    if (event.previousQuotationId() == null) {
      return;
    }
    quotations
        .findByIdForUpdate(event.previousQuotationId())
        .ifPresent(quotation -> quotation.release(event.actor(), event.at()));
  }
}
