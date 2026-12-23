package com.instancescale.common.web;

import java.io.IOException;

/**
 * 非 multipart 请求体超过 {@code instancescale.web.max-request-bytes}。
 */
public class RequestBodyTooLargeException extends IOException {

    public RequestBodyTooLargeException(long maxBytes) {
        super("request body exceeds " + maxBytes + " bytes");
    }
}
