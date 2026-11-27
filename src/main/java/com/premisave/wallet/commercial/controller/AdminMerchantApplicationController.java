package com.premisave.wallet.commercial.controller;

import com.premisave.wallet.commercial.config.properties.CommercialOnboardingProperties;
import com.premisave.wallet.commercial.dto.PageViews;
import com.premisave.wallet.commercial.dto.onboarding.DecisionRequest;
import com.premisave.wallet.commercial.dto.onboarding.DocumentVerdictRequest;
import com.premisave.wallet.commercial.dto.onboarding.NoteRequest;
import com.premisave.wallet.commercial.dto.onboarding.OnboardingViews;
import com.premisave.wallet.commercial.dto.onboarding.ReturnApplicationRequest;
import com.premisave.wallet.commercial.entity.onboarding.Actor;
import com.premisave.wallet.commercial.entity.onboarding.OnboardingApplication;
import com.premisave.wallet.commercial.enums.ErrorCode;
import com.premisave.wallet.commercial.enums.onboarding.OnboardingStatus;
import com.premisave.wallet.commercial.enums.onboarding.Permission;
import com.premisave.wallet.commercial.exception.CommercialException;
import com.premisave.wallet.commercial.service.onboarding.OnboardingReviewService;
import com.premisave.wallet.commercial.service.onboarding.OnboardingRules;
import com.premisave.wallet.commercial.service.onboarding.RolePolicy;
import com.premisave.wallet.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The merchant application review queue for the Premisave app. It is the same review the internal API offers, reached with a
 * staff member's normal sign in (ADMIN, FINANCE or OPERATIONS, enforced for /admin/**) instead of the service API key. The
 * signed in person becomes the actor, so every step lands on the timeline under their name and role, and the role rules in
 * commercial.onboarding.roles still decide what each role may do. Each application comes back with a "can" map saying which
 * steps this person may take right now, so the app shows only the buttons that will work.
 */
@RestController("commercialAdminMerchantApplicationController")
@RequestMapping("/admin/merchant-applications")
public class AdminMerchantApplicationController {

    private static final List<String> STAFF_ROLES = List.of("ADMIN", "FINANCE", "OPERATIONS");

    private final OnboardingReviewService review;
    private final CommercialOnboardingProperties props;

    public AdminMerchantApplicationController(OnboardingReviewService review, CommercialOnboardingProperties props) {
        this.review = review;
        this.props = props;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String merchantNumber,
            @RequestParam(required = false) String applicationId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        OnboardingStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = OnboardingStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw CommercialException.validation("status", "must be one of " + java.util.Arrays.toString(OnboardingStatus.values()));
            }
        }
        return Responses.page("Applications retrieved",
                review.list(parsed, merchantNumber, applicationId, PageViews.pageable(page, size, null)),
                AdminMerchantApplicationController::row);
    }

    @GetMapping("/{applicationId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(Authentication auth, @PathVariable String applicationId) {
        return Responses.ok("Application retrieved", detail(applicationId, role(auth)));
    }

    @GetMapping("/{applicationId}/documents/{documentId}/content")
    public ResponseEntity<byte[]> content(@PathVariable String applicationId, @PathVariable String documentId) {
        return DocumentResponses.of(review.download(applicationId, documentId));
    }

    @PostMapping("/{applicationId}/start-review")
    public ResponseEntity<ApiResponse<Map<String, Object>>> startReview(Authentication auth, HttpServletRequest http,
                                                                        @PathVariable String applicationId) {
        review.startReview(applicationId, actor(auth, http));
        return Responses.ok("Review started", detail(applicationId, role(auth)));
    }

    @PostMapping("/{applicationId}/notes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> note(Authentication auth, HttpServletRequest http,
                                                                 @PathVariable String applicationId,
                                                                 @Valid @RequestBody NoteRequest req) {
        review.addNote(applicationId, req.note(), actor(auth, http));
        return Responses.created("Note added", detail(applicationId, role(auth)));
    }

    @PostMapping("/{applicationId}/documents/{documentId}/verdict")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verdict(Authentication auth, HttpServletRequest http,
                                                                    @PathVariable String applicationId, @PathVariable String documentId,
                                                                    @Valid @RequestBody DocumentVerdictRequest req) {
        review.documentVerdict(applicationId, documentId, req, actor(auth, http));
        return Responses.ok("Document marked", detail(applicationId, role(auth)));
    }

    @PostMapping("/{applicationId}/return")
    public ResponseEntity<ApiResponse<Map<String, Object>>> returnForCorrection(Authentication auth, HttpServletRequest http,
                                                                                @PathVariable String applicationId,
                                                                                @Valid @RequestBody ReturnApplicationRequest req) {
        review.returnForCorrection(applicationId, req, actor(auth, http));
        return Responses.ok("Application returned for correction", detail(applicationId, role(auth)));
    }

    @PostMapping("/{applicationId}/approve")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approve(Authentication auth, HttpServletRequest http,
                                                                    @PathVariable String applicationId,
                                                                    @Valid @RequestBody(required = false) DecisionRequest req) {
        review.approve(applicationId, req, actor(auth, http));
        return Responses.ok("Application approved", detail(applicationId, role(auth)));
    }

    @PostMapping("/{applicationId}/reject")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reject(Authentication auth, HttpServletRequest http,
                                                                   @PathVariable String applicationId,
                                                                   @Valid @RequestBody DecisionRequest req) {
        review.reject(applicationId, req, actor(auth, http));
        return Responses.ok("Application rejected", detail(applicationId, role(auth)));
    }

    @PostMapping("/{applicationId}/reopen")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reopen(Authentication auth, HttpServletRequest http,
                                                                   @PathVariable String applicationId,
                                                                   @Valid @RequestBody DecisionRequest req) {
        review.reopen(applicationId, req, actor(auth, http));
        return Responses.ok("Application reopened", detail(applicationId, role(auth)));
    }

    // Views

    /** One line of the queue: the summary plus who applied, so the app can show their picture. */
    private static Map<String, Object> row(OnboardingApplication a) {
        Map<String, Object> m = new LinkedHashMap<>(OnboardingViews.summary(a));
        m.put("applicantName", a.getForm().getContactName());
        m.put("applicantEmail", a.getForm().getContactEmail());
        m.put("applicantRole", a.getForm().getApplicantRole());
        m.put("submittedVia", "Developers team");
        return m;
    }

    /** The application in full, its timeline, and what this role may do with it now. */
    private Map<String, Object> detail(String applicationId, String role) {
        Map<String, Object> m = new LinkedHashMap<>(review.get(applicationId));
        OnboardingStatus status = OnboardingStatus.valueOf(String.valueOf(m.get("status")));
        m.put("submittedVia", "Developers team");
        m.put("timeline", review.timeline(applicationId));
        Map<String, Object> can = new LinkedHashMap<>();
        can.put("startReview", allowed(role, Permission.REVIEW) && OnboardingRules.sourcesFor("startReview").contains(status));
        can.put("note", allowed(role, Permission.REVIEW));
        can.put("verdict", allowed(role, Permission.REVIEW) && status == OnboardingStatus.IN_REVIEW);
        can.put("returnForCorrection", allowed(role, Permission.RETURN) && OnboardingRules.sourcesFor("return").contains(status));
        can.put("approve", allowed(role, Permission.APPROVE) && OnboardingRules.sourcesFor("approve").contains(status));
        can.put("reject", allowed(role, Permission.REJECT) && OnboardingRules.sourcesFor("reject").contains(status));
        can.put("reopen", allowed(role, Permission.REOPEN) && OnboardingRules.sourcesFor("reopen").contains(status));
        m.put("can", can);
        m.put("yourRole", role);
        return m;
    }

    // Who is acting

    private boolean allowed(String role, Permission permission) {
        return RolePolicy.allows(props.roles(), role, permission);
    }

    /** The staff role of the signed in person, without the ROLE_ prefix. */
    private static String role(Authentication auth) {
        for (GrantedAuthority g : auth.getAuthorities()) {
            String name = g.getAuthority() == null ? "" : g.getAuthority().trim().toUpperCase(Locale.ROOT);
            if (name.startsWith("ROLE_")) name = name.substring(5);
            if (STAFF_ROLES.contains(name)) return name;
        }
        throw new CommercialException(ErrorCode.ROLE_NOT_PERMITTED, "Only staff may review merchant applications");
    }

    private static Actor actor(Authentication auth, HttpServletRequest http) {
        String id = (String) http.getAttribute("userId");
        if (id == null || id.isBlank()) id = auth.getName();
        return Actor.staff(id, auth.getName(), role(auth));
    }
}
