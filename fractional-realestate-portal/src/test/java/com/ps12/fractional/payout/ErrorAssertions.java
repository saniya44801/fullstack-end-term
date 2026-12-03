package com.ps12.fractional.payout;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;

import java.lang.reflect.Field;

final class ErrorAssertions {

    private ErrorAssertions() {
    }

    static ErrorCode codeOf(BusinessException exception) {
        for (Class<?> type = exception.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                try {
                    field.setAccessible(true);
                    Object value = field.get(exception);
                    if (value instanceof ErrorCode code) {
                        return code;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    continue;
                }
            }
        }
        throw new AssertionError("No ErrorCode found on " + exception.getClass().getName());
    }
}
