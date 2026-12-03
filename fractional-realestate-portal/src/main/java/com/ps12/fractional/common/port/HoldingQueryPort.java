package com.ps12.fractional.common.port;

import java.util.List;

public interface HoldingQueryPort {

    List<HoldingView> holdingsForProperty(Long propertyId);

    List<HoldingView> holdingsForInvestor(Long investorId);

    record HoldingView(Long propertyId, Long investorId, int units) {
    }
}
