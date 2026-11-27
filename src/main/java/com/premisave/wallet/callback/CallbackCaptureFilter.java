package com.premisave.wallet.callback;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Saves every callback and webhook a payment provider posts to this service (see CallbackRecorder.classify), together with
 * the answer the service gave. It only watches: the body is passed on unchanged, the answer is copied back unchanged, and a
 * failure to save is logged and ignored, so a provider never gets a different answer because of it.
 */
@Component
public class CallbackCaptureFilter extends OncePerRequestFilter {

    private final CallbackRecorder recorder;

    public CallbackCaptureFilter(CallbackRecorder recorder) {
        this.recorder = recorder;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || CallbackRecorder.classify(request.getRequestURI()).isEmpty();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CallbackRecorder.Kind kind = CallbackRecorder.classify(request.getRequestURI()).orElseThrow();
        ContentCachingRequestWrapper in = new ContentCachingRequestWrapper(request, 20_000);
        ContentCachingResponseWrapper out = new ContentCachingResponseWrapper(response);
        long started = System.nanoTime();
        try {
            chain.doFilter(in, out);
        } finally {
            try {
                String payload = new String(in.getContentAsByteArray(), StandardCharsets.UTF_8);
                String answer = new String(out.getContentAsByteArray(), StandardCharsets.UTF_8);
                recorder.record(request.getRequestURI(), "PROVIDER", kind, out.getStatus(),
                        (String) request.getAttribute(CallbackRecorder.OUTCOME), (String) request.getAttribute(CallbackRecorder.NOTE),
                        payload, answer, remote(request), (System.nanoTime() - started) / 1_000_000);
            } catch (RuntimeException e) {
                logger.warn("Could not save a callback: " + e.getMessage());
            }
            out.copyBodyToResponse();
        }
    }

    private static String remote(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}
