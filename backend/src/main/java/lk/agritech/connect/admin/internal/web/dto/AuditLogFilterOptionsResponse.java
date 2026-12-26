package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

/**
 * The choices of the audit search (ATC-097): only actions and tables that have rows.
 *
 * @param actions for example {@code PLOT_CHANGED}, by name
 * @param entities for example {@code plots}, by name
 */
public record AuditLogFilterOptionsResponse(List<String> actions, List<String> entities) {

}
