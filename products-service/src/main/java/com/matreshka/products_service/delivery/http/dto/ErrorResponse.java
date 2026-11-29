package com.matreshka.products_service.delivery.http.dto;

import java.util.Map;

public record ErrorResponse(String message, Map<String, String> errors) {
}
