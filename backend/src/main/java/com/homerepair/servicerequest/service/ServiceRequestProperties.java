package com.homerepair.servicerequest.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Service request settings ({@code app.service-requests.*}).
 *
 * @param maxVideoSize largest accepted video attachment ({@code
 *     APP_SERVICE_REQUEST_MAX_VIDEO_SIZE})
 */
@ConfigurationProperties("app.service-requests")
public record ServiceRequestProperties(@DefaultValue("20MB") DataSize maxVideoSize) {}
