package com.homerepair.worker.security;

import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.enums.Role;
import com.homerepair.worker.service.WorkerVerificationStatusService;
import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

/**
 * Grants access to service-provider endpoints only to WORKERs whose verification is APPROVED.
 *
 * <p>The status is read from the database on every request instead of from the access token, so an
 * approval or a revocation takes effect immediately. A worker who is not approved gets {@code 403
 * WORKER_VERIFICATION_REQUIRED} (see {@link #VERIFICATION_REQUIRED_ATTRIBUTE}).
 */
@Component
public class ApprovedWorkerAuthorizationManager
    implements AuthorizationManager<RequestAuthorizationContext> {

  /** Request attribute telling the access-denied handler which error code to report. */
  public static final String VERIFICATION_REQUIRED_ATTRIBUTE =
      ApprovedWorkerAuthorizationManager.class.getName() + ".VERIFICATION_REQUIRED";

  private final WorkerVerificationStatusService statusService;

  public ApprovedWorkerAuthorizationManager(WorkerVerificationStatusService statusService) {
    this.statusService = statusService;
  }

  @Override
  public AuthorizationResult authorize(
      Supplier<? extends Authentication> authentication, RequestAuthorizationContext context) {
    Authentication auth = authentication.get();
    if (auth == null
        || !auth.isAuthenticated()
        || !(auth.getPrincipal() instanceof AuthenticatedUser user)
        || user.role() != Role.WORKER) {
      return new AuthorizationDecision(false);
    }
    if (statusService.isApproved(user.id())) {
      return new AuthorizationDecision(true);
    }
    context.getRequest().setAttribute(VERIFICATION_REQUIRED_ATTRIBUTE, Boolean.TRUE);
    return new AuthorizationDecision(false);
  }
}
