package com.homerepair.quotation.service;

import com.homerepair.chat.ChatBusinessEvents;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.quotation.enums.QuotationClosedReason;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.servicerequest.event.ServiceRequestCancelled;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Closes the active quotations of a cancelled request, in the cancelling transaction. */
@Component
class QuotationCancellationListener {

  private final ChatBusinessEvents chat;
  private final BusinessNotifications notifications;
  private final QuotationRepository quotations;

  QuotationCancellationListener(
      ChatBusinessEvents chat,
      BusinessNotifications notifications,
      QuotationRepository quotations) {
    this.chat = chat;
    this.notifications = notifications;
    this.quotations = quotations;
  }

  @EventListener
  void onCancelled(ServiceRequestCancelled event) {
    quotations
        .findByRequestAndStatusForUpdate(event.request().getId(), QuotationStatus.SUBMITTED)
        .forEach(quotation -> {
          quotation.close(QuotationClosedReason.REQUEST_CANCELLED, event.actor(), event.at());
          chat.quotationChanged(quotation);
          notifications.quotation(
              quotation, false, "cancelled", "Yêu cầu dịch vụ đã bị hủy", event.at());
        });
  }
}
