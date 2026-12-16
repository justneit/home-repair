package com.homerepair.booking.controller;

import com.homerepair.booking.service.CustomerBookingService.PhotoContent;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Private completion photos: never cached, sniffing disabled, sandboxed. */
final class PhotoResponses {

  private PhotoResponses() {}

  static ResponseEntity<byte[]> of(PhotoContent photo) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(photo.contentType()))
        .contentLength(photo.content().length)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename(photo.filename()).build().toString())
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(photo.content());
  }
}
