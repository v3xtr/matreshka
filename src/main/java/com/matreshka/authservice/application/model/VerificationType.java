package com.matreshka.authservice.application.model;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.List;
import java.util.Locale;

public enum VerificationType {

    EMAIL {
        @Override
        public String normalize(String target) {
            return target.trim().toLowerCase(Locale.ROOT);
        }

        @Override
        public List<String> lookupVariants(String normalizedTarget) {
            return List.of(normalizedTarget);
        }
    },

    SMS {
        @Override
        public String normalize(String target) {
            String digits = target.replaceAll("\\D", "");

            if (digits.length() == 11 && digits.startsWith("8")) {
                digits = "7" + digits.substring(1);
            }

            if (digits.length() == 10) {
                digits = "7" + digits;
            }

            return "+" + digits;
        }

        @Override
        public List<String> lookupVariants(String normalizedTarget) {
            String digits = normalizedTarget.substring(1);

            if (digits.length() != 11) {
                return List.of(normalizedTarget, digits);
            }

            return List.of(normalizedTarget, digits, "8" + digits.substring(1), digits.substring(1));
        }
    };

    /**
     * Приводит адресата к каноническому виду: по нему строится ключ в Redis и ищется пользователь.
     */
    public abstract String normalize(String target);

    /**
     * Форматы, в которых адресат мог быть сохранён в базе до нормализации.
     */
    public abstract List<String> lookupVariants(String normalizedTarget);

    @JsonCreator
    public static VerificationType fromString(String value) {
        return VerificationType.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    public static VerificationType ofLogin(String login) {
        String trimmedLogin = login.trim();

        return trimmedLogin.startsWith("+") || trimmedLogin.matches("\\d+") ? SMS : EMAIL;
    }
}
