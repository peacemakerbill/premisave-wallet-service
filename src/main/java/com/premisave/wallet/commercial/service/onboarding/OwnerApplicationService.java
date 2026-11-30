package com.premisave.wallet.commercial.service.onboarding;

import com.premisave.wallet.commercial.config.properties.CommercialOnboardingProperties;
import com.premisave.wallet.commercial.dto.Views;
import com.premisave.wallet.commercial.dto.merchant.CreateMerchantRequest;
import com.premisave.wallet.commercial.dto.onboarding.OnboardingFormRequest;
import com.premisave.wallet.commercial.dto.onboarding.SubmitApplicationRequest;
import com.premisave.wallet.commercial.dto.onboarding.WalletApplicationRequest;
import com.premisave.wallet.commercial.entity.onboarding.Actor;
import com.premisave.wallet.commercial.service.MerchantService;
import com.premisave.wallet.commercial.dto.onboarding.OnboardingViews;
import com.premisave.wallet.commercial.entity.onboarding.BusinessForm;
import com.premisave.wallet.commercial.entity.onboarding.Director;
import com.premisave.wallet.commercial.entity.onboarding.OnboardingApplication;
import com.premisave.wallet.commercial.entity.onboarding.OnboardingDocument;
import com.premisave.wallet.commercial.enums.Environment;
import com.premisave.wallet.commercial.enums.ErrorCode;
import com.premisave.wallet.commercial.enums.onboarding.OnboardingEventType;
import com.premisave.wallet.commercial.enums.onboarding.OnboardingStatus;
import com.premisave.wallet.commercial.exception.CommercialException;
import com.premisave.wallet.commercial.repository.MerchantProfileRepository;
import com.premisave.wallet.commercial.repository.onboarding.OnboardingApplicationRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The wallet owner's side of onboarding. A developer may apply for a business and name a Premisave wallet on the form; the
 * owner of that wallet, signed in with it, can follow the application and see the merchant number once it is approved.
 * The owner only reads. What they see leaves out ID numbers and tax pins, and the merchant number stays hidden until the
 * application is approved.
 */
@Service("commercialOwnerApplicationService")
public class OwnerApplicationService {

    private final OnboardingApplicationRepository applications;
    private final MerchantProfileRepository merchants;
    private final OnboardingTimeline timeline;
    private final OnboardingService onboarding;
    private final MerchantService merchantService;
    private final CommercialOnboardingProperties props;
    private final WalletDirectory wallets;

    /** Marks an application the wallet owner started from the Premisave app. */
    public static final String SOURCE_WALLET = "WALLET";

    public OwnerApplicationService(OnboardingApplicationRepository applications, MerchantProfileRepository merchants,
                                   OnboardingTimeline timeline, OnboardingService onboarding, MerchantService merchantService,
                                   CommercialOnboardingProperties props, WalletDirectory wallets) {
        this.applications = applications;
        this.merchants = merchants;
        this.timeline = timeline;
        this.onboarding = onboarding;
        this.merchantService = merchantService;
        this.props = props;
        this.wallets = wallets;
    }

    // ---- Applications the owner makes from the Premisave app ----

    /**
     * Starts a merchant application for the signed in wallet owner. The business is added under an account of its own for
     * this person (so it never mixes with a developer account), the wallet is linked to it, and the application opens as a
     * draft for the owner to complete. The same business name and country cannot be started twice.
     */
    public Map<String, Object> create(String ownerEmail, String ownerUserId, WalletApplicationRequest req) {
        if (ownerEmail == null || ownerEmail.isBlank() || ownerUserId == null || ownerUserId.isBlank()) {
            throw CommercialException.invalidState("Sign in with your wallet to apply");
        }
        String account = ownerEmail.trim().toLowerCase(Locale.ROOT);
        WalletDirectory.WalletRef wallet = wallets.find(account)
                .orElseThrow(() -> CommercialException.validation("wallet", "open your Premisave wallet before applying"));
        if (wallet.frozen()) {
            throw CommercialException.validation("wallet", "your wallet is frozen, so an application cannot be started");
        }
        String contactEmail = req.contactEmail() == null || req.contactEmail().isBlank() ? account : req.contactEmail().trim();
        String ownerAccountId = "wallet-" + ownerUserId.trim();
        Map<String, Object> merchant = merchantService.create(new CreateMerchantRequest(ownerAccountId, req.businessName().trim(),
                null, req.country(), contactEmail, req.contactPhone(), req.defaultCurrency(), null));
        String merchantId = String.valueOf(merchant.get("merchantId"));
        // Makes sure there is an application even for a merchant that was created before onboarding was switched on.
        onboarding.start(merchantId);
        onboarding.saveForm(merchantId, new OnboardingFormRequest(null, null, req.tradingName(), null, null, null, null, null,
                null, null, null, null, req.contactName(), null, null, null, account, Boolean.FALSE, "Owner"),
                Actor.applicant(ownerUserId));
        OnboardingApplication a = applications.findByMerchantId(merchantId)
                .orElseThrow(() -> new CommercialException(ErrorCode.APPLICATION_NOT_FOUND, "Application not found"));
        a.setSource(SOURCE_WALLET);
        applications.save(a);
        return form(account, a.getApplicationId());
    }

    /** The whole application as its owner wrote it, with what is still missing. Only for applications made from the app. */
    public Map<String, Object> form(String ownerEmail, String applicationId) {
        OnboardingApplication a = ownApplication(ownerEmail, applicationId);
        return OnboardingViews.application(a, false, props.requiredDocuments(), onboarding.missingFor(a));
    }

    public Map<String, Object> saveForm(String ownerEmail, String applicationId, OnboardingFormRequest req, String ownerUserId) {
        OnboardingApplication a = ownApplication(ownerEmail, applicationId);
        // The wallet link and "on behalf" are fixed when the application starts, so they cannot be changed from here.
        OnboardingFormRequest safe = new OnboardingFormRequest(req.businessType(), req.registeredName(), req.tradingName(),
                req.registrationNumber(), req.taxPin(), req.country(), req.city(), req.physicalAddress(), req.website(),
                req.industry(), req.businessDescription(), req.expectedMonthlyVolumeUsd(), req.contactName(),
                req.contactEmail(), req.contactPhone(), req.directors(), null, null, req.applicantRole());
        return onboarding.saveForm(a.getMerchantId(), safe, Actor.applicant(ownerUserId));
    }

    public Map<String, Object> uploadDocument(String ownerEmail, String applicationId, String type, String fileName,
                                              String contentType, String contentBase64, String ownerUserId) {
        OnboardingApplication a = ownApplication(ownerEmail, applicationId);
        if (contentBase64 == null || contentBase64.length() > props.maxDocumentBytes() * 4 / 3 + 16) {
            throw CommercialException.validation("contentBase64",
                    "is larger than " + (props.maxDocumentBytes() / (1024 * 1024)) + " MB once decoded");
        }
        byte[] bytes;
        try {
            bytes = Base64.getMimeDecoder().decode(contentBase64);
        } catch (IllegalArgumentException e) {
            throw CommercialException.validation("contentBase64", "is not valid base64");
        }
        return onboarding.uploadDocument(a.getMerchantId(), type, fileName, contentType, bytes, Actor.applicant(ownerUserId));
    }

    public Map<String, Object> removeDocument(String ownerEmail, String applicationId, String documentId, String ownerUserId) {
        OnboardingApplication a = ownApplication(ownerEmail, applicationId);
        return onboarding.removeDocument(a.getMerchantId(), documentId, Actor.applicant(ownerUserId));
    }

    public Map<String, Object> submit(String ownerEmail, String applicationId, SubmitApplicationRequest req, String ownerUserId) {
        OnboardingApplication a = ownApplication(ownerEmail, applicationId);
        return onboarding.submit(a.getMerchantId(), req, Actor.applicant(ownerUserId));
    }

    /** An application of this wallet that the owner started from the app, so the owner may change it. */
    private OnboardingApplication ownApplication(String ownerEmail, String applicationId) {
        OnboardingApplication a = mine(ownerEmail).stream().filter(x -> x.getApplicationId().equals(applicationId)).findFirst()
                .orElseThrow(() -> new CommercialException(ErrorCode.APPLICATION_NOT_FOUND, "Application not found"));
        if (!SOURCE_WALLET.equals(a.getSource())) {
            throw CommercialException.invalidState("This application was made by the developers team, so it is changed there");
        }
        return a;
    }

    /** Every application that names this wallet, newest first, in short form. */
    public Map<String, Object> list(String ownerEmail) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (OnboardingApplication a : mine(ownerEmail)) out.add(summary(a));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("applications", out);
        m.put("count", out.size());
        return m;
    }

    /** One application in full. An application that does not name this wallet is not found, as if it did not exist. */
    public Map<String, Object> get(String ownerEmail, String applicationId) {
        OnboardingApplication a = mine(ownerEmail).stream().filter(x -> x.getApplicationId().equals(applicationId)).findFirst()
                .orElseThrow(() -> new CommercialException(ErrorCode.APPLICATION_NOT_FOUND, "Application not found"));
        Map<String, Object> m = summary(a);
        BusinessForm f = a.getForm();
        m.put("applicant", applicant(f));
        m.put("form", form(f));
        m.put("documents", a.getDocuments().stream().map(OwnerApplicationService::document).toList());
        m.put("returnItems", a.getReturnItems().stream().map(i -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("field", i.getField());
            r.put("message", i.getMessage());
            r.put("addressed", i.isAddressed());
            return r;
        }).toList());
        if (a.getDecisionMessage() != null || a.getDecidedAt() != null) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("message", a.getDecisionMessage());
            d.put("decidedAt", Views.iso(a.getDecidedAt()));
            m.put("decision", d);
        }
        m.put("timeline", timeline.of(a.getApplicationId(), true).stream()
                .filter(e -> e.getType() != OnboardingEventType.EMAIL_SENT && e.getType() != OnboardingEventType.EMAIL_FAILED)
                .map(e -> OnboardingViews.event(e, false)).toList());
        return m;
    }

    /** One attached file of an application that names this wallet, for the owner to open. Anyone else gets "not found". */
    public OnboardingService.DocumentFile download(String ownerEmail, String applicationId, String documentId) {
        OnboardingApplication a = mine(ownerEmail).stream().filter(x -> x.getApplicationId().equals(applicationId)).findFirst()
                .orElseThrow(() -> new CommercialException(ErrorCode.APPLICATION_NOT_FOUND, "Application not found"));
        return onboarding.fetch(a, documentId);
    }

    /** The merchant numbers of approved applications that name this wallet. */
    public Map<String, Object> merchantNumbers(String ownerEmail) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (OnboardingApplication a : mine(ownerEmail)) {
            if (a.getStatus() != OnboardingStatus.APPROVED) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("merchantNumber", a.getMerchantNumber());
            m.put("businessName", a.getForm().getRegisteredName());
            m.put("country", a.getForm().getCountry());
            m.put("approvedAt", Views.iso(a.getDecidedAt()));
            m.put("applicationId", a.getApplicationId());
            String production = merchants.findById(a.getMerchantId()).map(p -> p.statusFor(Environment.LIVE).name()).orElse(null);
            m.put("productionStatus", production);
            out.add(m);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("merchantNumbers", out);
        m.put("count", out.size());
        return m;
    }

    private List<OnboardingApplication> mine(String ownerEmail) {
        if (ownerEmail == null || ownerEmail.isBlank()) return List.of();
        return applications.findByLinkedWalletAccountOrderByCreatedAtDesc(ownerEmail.trim().toLowerCase(Locale.ROOT));
    }

    private Map<String, Object> summary(OnboardingApplication a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("applicationId", a.getApplicationId());
        m.put("businessName", a.getForm().getRegisteredName());
        m.put("country", a.getForm().getCountry());
        m.put("status", a.getStatus().name());
        m.put("progress", OwnerProgress.of(a.getStatus()));
        m.put("appliedOnBehalf", a.getForm().isOnBehalf());
        // Who filled the application in, so the app can show them with their picture. It comes from the developers team
        // (a developer applies for a business and names this wallet on the form) or from the wallet owner in the app.
        m.put("applicantName", a.getForm().getContactName());
        m.put("applicantEmail", a.getForm().getContactEmail());
        m.put("applicantRole", a.getForm().getApplicantRole());
        boolean fromWallet = SOURCE_WALLET.equals(a.getSource());
        m.put("submittedVia", fromWallet ? "Premisave wallet" : "Developers team");
        m.put("source", fromWallet ? "WALLET" : "DEVELOPERS");
        m.put("editable", fromWallet && a.getStatus().editable());
        // What is still needed, so a list card can say what to do next without opening the application: the document
        // types still to upload, and how many other items of the form are missing.
        if (a.getStatus().editable()) {
            List<String> pending = new ArrayList<>();
            int otherItems = 0;
            for (Map<String, String> item : onboarding.missingFor(a)) {
                String field = item.get("field");
                if (field != null && field.startsWith("document:")) pending.add(field.substring("document:".length()));
                else otherItems++;
            }
            m.put("pendingDocuments", pending);
            m.put("missingItems", otherItems);
        }
        m.put("merchantNumber", a.getStatus() == OnboardingStatus.APPROVED ? a.getMerchantNumber() : null);
        m.put("productionStatus", a.getStatus() == OnboardingStatus.APPROVED
                ? merchants.findById(a.getMerchantId()).map(p -> p.statusFor(Environment.LIVE).name()).orElse(null) : null);
        m.put("submittedAt", Views.iso(a.getSubmittedAt()));
        m.put("decidedAt", Views.iso(a.getDecidedAt()));
        m.put("updatedAt", Views.iso(a.getUpdatedAt()));
        return m;
    }

    private static Map<String, Object> applicant(BusinessForm f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", f.getContactName());
        m.put("email", f.getContactEmail());
        m.put("phone", f.getContactPhone());
        m.put("onBehalf", f.isOnBehalf());
        m.put("role", f.getApplicantRole());
        return m;
    }

    /** The business details, without ID numbers, and with the tax pin cut down to its last characters. */
    static Map<String, Object> form(BusinessForm f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("businessType", f.getBusinessType() == null ? null : f.getBusinessType().name());
        m.put("registeredName", f.getRegisteredName());
        m.put("tradingName", f.getTradingName());
        m.put("registrationNumber", f.getRegistrationNumber());
        m.put("taxPin", mask(f.getTaxPin()));
        m.put("country", f.getCountry());
        m.put("city", f.getCity());
        m.put("industry", f.getIndustry());
        m.put("website", f.getWebsite());
        m.put("businessDescription", f.getBusinessDescription());
        List<Map<String, Object>> directors = new ArrayList<>();
        for (Director d : f.getDirectors() == null ? List.<Director>of() : f.getDirectors()) {
            Map<String, Object> dm = new LinkedHashMap<>();
            dm.put("fullName", d.getFullName());
            dm.put("role", d.getRole());
            dm.put("ownershipPercent", d.getOwnershipPercent());
            directors.add(dm);
        }
        m.put("directors", directors);
        return m;
    }

    private static Map<String, Object> document(OnboardingDocument d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("documentId", d.getDocumentId());
        m.put("type", d.getType() == null ? null : d.getType().name());
        m.put("fileName", d.getFileName());
        m.put("contentType", d.getContentType());
        m.put("sizeBytes", d.getSizeBytes());
        m.put("verdict", d.getVerdict().name());
        m.put("uploadedAt", Views.iso(d.getUploadedAt()));
        return m;
    }

    /** All but the last 3 characters hidden. Short values are hidden entirely. */
    static String mask(String s) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        if (t.length() <= 4) return "***";
        return "*".repeat(t.length() - 3) + t.substring(t.length() - 3);
    }
}
