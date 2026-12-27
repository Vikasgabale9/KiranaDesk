package com.kirana.catalog.domain;

public final class BarcodeRules {
    private BarcodeRules() {}

    public static String normalizeAndValidate(String rawBarcode, BarcodeType type) {
        if (rawBarcode == null || rawBarcode.isBlank() || rawBarcode.trim().length() > 64) {
            throw new IllegalArgumentException("Barcode is required and must not exceed 64 characters.");
        }
        String barcode = rawBarcode.trim().toUpperCase();
        BarcodeType effectiveType = type == null ? BarcodeType.OTHER : type;

        switch (effectiveType) {
            case EAN_13 -> validateMod10(barcode, 13, true, "EAN-13");
            case UPC_A -> validateMod10(barcode, 12, false, "UPC-A");
            case INTERNAL, OTHER -> {
                if (!barcode.matches("[A-Z0-9._/-]{3,64}")) {
                    throw new IllegalArgumentException("Barcode contains unsupported characters.");
                }
            }
        }
        return barcode;
    }

    private static void validateMod10(
            String barcode, int expectedLength, boolean ean, String label) {
        if (!barcode.matches("[0-9]{" + expectedLength + "}")) {
            throw new IllegalArgumentException(label + " barcode must contain exactly "
                    + expectedLength + " digits.");
        }

        int sum = 0;
        int dataLength = expectedLength - 1;
        for (int index = 0; index < dataLength; index++) {
            int digit = barcode.charAt(index) - '0';
            int positionFromLeft = index + 1;
            int weight;
            if (ean) {
                weight = positionFromLeft % 2 == 0 ? 3 : 1;
            } else {
                weight = positionFromLeft % 2 == 1 ? 3 : 1;
            }
            sum += digit * weight;
        }
        int expectedCheckDigit = (10 - (sum % 10)) % 10;
        int actualCheckDigit = barcode.charAt(expectedLength - 1) - '0';
        if (expectedCheckDigit != actualCheckDigit) {
            throw new IllegalArgumentException(label + " barcode has an invalid check digit.");
        }
    }
}
