package com.homerepair.quotation.service;

import com.homerepair.chat.ChatBusinessEvents;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.quotation.enums.QuotationClosedReason;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.servicerequest.repository.ServiceRequestRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RequestExpiry {
  private final ServiceRequestRepository requests;
  private final QuotationRepository quotations;
  private final ChatBusinessEvents chat;
  private final NotificationService notices;
  private final BusinessNotifications notifications;
  private final Clock clock;

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void process(long id) {
    var request = requests.findByIdForUpdate(id).orElse(null);
    if (request == null || request.getStatus() != ServiceRequestStatus.OPEN) return;
    var now = clock.instant();
    boolean expired = request.due(now);
    var link = "/customer/requests/" + id;
    long customer = request.getCustomer().getId();
    for (var quote : quotations.findByRequestAndStatusForUpdate(id, QuotationStatus.SUBMITTED)) {
      if (!expired && !CustomerQuotationService.expired(quote, now)) continue;
      quote.close(
          expired ? QuotationClosedReason.REQUEST_EXPIRED : QuotationClosedReason.EXPIRED,
          null,
          now);
      request.quotationDeactivated();
      chat.quotationChanged(quote);
      notifications.quotation(
          quote,
          false,
          "expired",
          expired ? "Yêu cầu đã hết hạn" : "Báo giá hết hạn. Bạn có thể gửi báo giá mới.",
          now);
      if (!expired)
        notices.notify(
            customer,
            0,
            new Notice(
                "quote:expired:" + quote.getId(),
                "Một báo giá đã hết hạn. Bạn có thể tiếp tục nhận báo giá mới.",
                link),
            now);
    }
    if (expired) {
      String key = "request:expired:" + id + ":" + request.getUpdatedAt().toEpochMilli();
      request.expire(now);
      notices.notify(
          customer,
          0,
          new Notice(key, "Yêu cầu tìm thợ đã hết hạn. Bạn có thể chọn giờ mới và đăng lại.", link),
          now);
    }
  }
}
