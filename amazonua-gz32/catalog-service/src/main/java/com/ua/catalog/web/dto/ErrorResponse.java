package com.ua.catalog.web.dto;

import java.util.List;

/** Єдиний формат тіла помилки API (заняття 3/2). */
public record ErrorResponse(int status, String error, String message, List<String> details) {
}
