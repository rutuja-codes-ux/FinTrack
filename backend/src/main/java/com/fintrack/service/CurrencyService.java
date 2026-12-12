package com.fintrack.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * Provides multi-currency conversion rates and metadata relative to USD.
 */
@Service
public class CurrencyService {

    public record CurrencyInfo(String code, String symbol, String name, BigDecimal rateFromUsd) {}

    private static final List<CurrencyInfo> SUPPORTED = List.of(
        new CurrencyInfo("USD", "$", "US Dollar", new BigDecimal("1.0000")),
        new CurrencyInfo("EUR", "€", "Euro", new BigDecimal("0.9200")),
        new CurrencyInfo("GBP", "£", "British Pound", new BigDecimal("0.7900")),
        new CurrencyInfo("INR", "₹", "Indian Rupee", new BigDecimal("84.5000")),
        new CurrencyInfo("JPY", "¥", "Japanese Yen", new BigDecimal("152.0000")),
        new CurrencyInfo("CAD", "C$", "Canadian Dollar", new BigDecimal("1.4000")),
        new CurrencyInfo("AUD", "A$", "Australian Dollar", new BigDecimal("1.5300")),
        new CurrencyInfo("SGD", "S$", "Singapore Dollar", new BigDecimal("1.3400")),
        new CurrencyInfo("AED", "AED", "UAE Dirham", new BigDecimal("3.6725")),
        new CurrencyInfo("CHF", "CHF", "Swiss Franc", new BigDecimal("0.8800"))
    );

    private static final Map<String, CurrencyInfo> BY_CODE = SUPPORTED.stream()
        .collect(java.util.stream.Collectors.toMap(CurrencyInfo::code, c -> c));

    public List<CurrencyInfo> listSupported() {
        return SUPPORTED;
    }

    public boolean isSupported(String code) {
        return code != null && BY_CODE.containsKey(code.toUpperCase());
    }

    public BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency) {
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        String from = fromCurrency == null ? "USD" : fromCurrency.toUpperCase();
        String to = toCurrency == null ? "USD" : toCurrency.toUpperCase();
        if (from.equals(to)) {
            return amount.setScale(2, RoundingMode.HALF_UP);
        }
        CurrencyInfo fromInfo = BY_CODE.getOrDefault(from, BY_CODE.get("USD"));
        CurrencyInfo toInfo = BY_CODE.getOrDefault(to, BY_CODE.get("USD"));

        BigDecimal usdAmount = amount.divide(fromInfo.rateFromUsd(), 8, RoundingMode.HALF_UP);
        return usdAmount.multiply(toInfo.rateFromUsd()).setScale(2, RoundingMode.HALF_UP);
    }
}
