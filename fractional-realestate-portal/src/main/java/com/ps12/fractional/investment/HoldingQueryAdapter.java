package com.ps12.fractional.investment;

import java.util.List;

import com.ps12.fractional.common.port.HoldingQueryPort;
import com.ps12.fractional.common.port.HoldingQueryPort.HoldingView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class HoldingQueryAdapter implements HoldingQueryPort {
    private final JdbcTemplate jdbc;

    public HoldingQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public List<HoldingView> holdingsForProperty(Long propertyId) {
        return jdbc.query(
            "SELECT property_id, investor_id, units FROM holdings WHERE property_id=? ORDER BY investor_id",
            (rs, rowNum) -> new HoldingView(
                rs.getLong("property_id"), rs.getLong("investor_id"), rs.getInt("units")),
            propertyId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public List<HoldingView> holdingsForInvestor(Long investorId) {
        return jdbc.query(
            "SELECT property_id, investor_id, units FROM holdings WHERE investor_id=? ORDER BY property_id",
            (rs, rowNum) -> new HoldingView(
                rs.getLong("property_id"), rs.getLong("investor_id"), rs.getInt("units")),
            investorId);
    }
}
