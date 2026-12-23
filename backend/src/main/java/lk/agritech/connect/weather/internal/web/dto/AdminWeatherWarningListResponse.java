package lk.agritech.connect.weather.internal.web.dto;

import java.util.List;

/**
 * One page of the administrators' warning list (ATC-035), newest issue time first.
 *
 * @param page the page number, from 0
 */
public record AdminWeatherWarningListResponse(List<AdminWeatherWarningResponse> items, int page, int size,
		long totalItems, int totalPages) {

}
