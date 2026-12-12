package com.fintrack.dto.account;

import java.math.BigDecimal;
import java.util.List;

public record AccountsSummaryResponse(
    List<AccountResponse> accounts,
    BigDecimal totalBalance,
    String currency
) {}
