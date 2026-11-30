package com.premisave.wallet.commercial.controller;

import com.premisave.wallet.commercial.dto.onboarding.OnboardingFormRequest;
import com.premisave.wallet.commercial.dto.onboarding.SubmitApplicationRequest;
import com.premisave.wallet.commercial.dto.onboarding.UploadDocumentRequest;
import com.premisave.wallet.commercial.dto.onboarding.WalletApplicationRequest;
import com.premisave.wallet.commercial.service.onboarding.OwnerApplicationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import com.premisave.wallet.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * For the owner of a Premisave wallet that a merchant application names. Used by the Premisave app, so it sits under /wallet
 * like the other consumer endpoints and is authenticated as the wallet owner (the account is the token's email). The owner can
 * read every application that names the wallet, and start, fill in, document and submit the ones they started themselves.
 */
@RestController("commercialWalletMerchantApplicationController")
@RequestMapping("/wallet")
public class WalletMerchantApplicationController {

    private final OwnerApplicationService owner;

    public WalletMerchantApplicationController(OwnerApplicationService owner) {
        this.owner = owner;
    }

    /** The applications that name this wallet, with how far each has got. */
    @GetMapping("/merchant-applications")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success("Applications retrieved", owner.list(auth.getName())));
    }

    /** One application in full: details, documents, what was asked to be fixed, the decision and the timeline. */
    @GetMapping("/merchant-applications/{applicationId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(Authentication auth, @PathVariable String applicationId) {
        return ResponseEntity.ok(ApiResponse.success("Application retrieved", owner.get(auth.getName(), applicationId)));
    }

    /** One attached file of an application, so the owner can read it in the app. */
    @GetMapping("/merchant-applications/{applicationId}/documents/{documentId}/content")
    public ResponseEntity<byte[]> document(Authentication auth, @PathVariable String applicationId, @PathVariable String documentId) {
        return DocumentResponses.of(owner.download(auth.getName(), applicationId, documentId));
    }

    /** The merchant (PRM) numbers linked to this wallet, once their applications are approved. */
    @GetMapping("/merchant-numbers")
    public ResponseEntity<ApiResponse<Map<String, Object>>> merchantNumbers(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success("Merchant numbers retrieved", owner.merchantNumbers(auth.getName())));
    }

    private static String userId(HttpServletRequest request, Authentication auth) {
        Object claim = request.getAttribute("userId");
        return claim instanceof String s && !s.isBlank() ? s : auth.getName();
    }

    /** Starts an application for the signed in owner. It opens as a draft, to be filled in and submitted. */
    @PostMapping("/merchant-applications")
    public ResponseEntity<ApiResponse<Map<String, Object>>> start(Authentication auth, HttpServletRequest request,
                                                                   @Valid @RequestBody WalletApplicationRequest body) {
        return Responses.created("Application started", owner.create(auth.getName(), userId(request, auth), body));
    }

    /** The application as its owner wrote it, with what is still missing. Only for applications started in the app. */
    @GetMapping("/merchant-applications/{applicationId}/form")
    public ResponseEntity<ApiResponse<Map<String, Object>>> form(Authentication auth, @PathVariable String applicationId) {
        return Responses.ok("Application retrieved", owner.form(auth.getName(), applicationId));
    }

    @PutMapping("/merchant-applications/{applicationId}/form")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveForm(Authentication auth, HttpServletRequest request,
                                                                      @PathVariable String applicationId,
                                                                      @Valid @RequestBody OnboardingFormRequest body) {
        return Responses.ok("Application saved", owner.saveForm(auth.getName(), applicationId, body, userId(request, auth)));
    }

    @PostMapping("/merchant-applications/{applicationId}/documents")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upload(Authentication auth, HttpServletRequest request,
                                                                    @PathVariable String applicationId,
                                                                    @Valid @RequestBody UploadDocumentRequest body) {
        return Responses.created("Document uploaded", owner.uploadDocument(auth.getName(), applicationId, body.type(),
                body.fileName(), body.contentType(), body.contentBase64(), userId(request, auth)));
    }

    @DeleteMapping("/merchant-applications/{applicationId}/documents/{documentId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> removeDocument(Authentication auth, HttpServletRequest request,
                                                                            @PathVariable String applicationId,
                                                                            @PathVariable String documentId) {
        return Responses.ok("Document removed", owner.removeDocument(auth.getName(), applicationId, documentId, userId(request, auth)));
    }

    @PostMapping("/merchant-applications/{applicationId}/submit")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submit(Authentication auth, HttpServletRequest request,
                                                                    @PathVariable String applicationId,
                                                                    @Valid @RequestBody(required = false) SubmitApplicationRequest body) {
        return Responses.ok("Application submitted", owner.submit(auth.getName(), applicationId, body, userId(request, auth)));
    }
}
