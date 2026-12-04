package com.yubi.bondpricing.api.error;

import java.time.Instant;

public record ApiError(
        String error,
        String message,
        Instant timestamp
) {}