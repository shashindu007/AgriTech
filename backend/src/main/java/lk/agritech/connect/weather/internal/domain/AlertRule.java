package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;

/**
 * One row of {@code weather_alert_rules} (ATC-034).
 *
 * @param id the rule ID
 * @param cropId only for this crop, or {@code null} for every crop
 * @param cropStage only in this stage, or {@code null} for every stage
 * @param condition what the rule looks at
 * @param threshold from this value on there is a risk
 */
public record AlertRule(int id, Integer cropId, String cropStage, AlertCondition condition, BigDecimal threshold) {

}
