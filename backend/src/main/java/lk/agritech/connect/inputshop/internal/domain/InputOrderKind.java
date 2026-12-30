package lk.agritech.connect.inputshop.internal.domain;

import java.util.List;
import java.util.Map;

/**
 * What a farmer sent to a dealer, and the steps the dealer can take with it (ATC-083).
 * This is the only place with these rules. Nothing comes after a completed or cancelled
 * one, so those are locked.
 */
public enum InputOrderKind {

	/** Products the farmer wants to buy. */
	ORDER(Map.of(InputOrderStatus.NEW, List.of(InputOrderStatus.CONFIRMED, InputOrderStatus.CANCELLED),
			InputOrderStatus.CONFIRMED, List.of(InputOrderStatus.READY, InputOrderStatus.CANCELLED),
			InputOrderStatus.READY, List.of(InputOrderStatus.COMPLETED, InputOrderStatus.CANCELLED))),

	/** A question. There is nothing to collect, so it is only answered or closed. */
	ENQUIRY(Map.of(InputOrderStatus.NEW, List.of(InputOrderStatus.COMPLETED, InputOrderStatus.CANCELLED)));

	private final Map<InputOrderStatus, List<InputOrderStatus>> steps;

	InputOrderKind(Map<InputOrderStatus, List<InputOrderStatus>> steps) {
		this.steps = steps;
	}

	/** What the dealer can choose now, the normal next step first. */
	public List<InputOrderStatus> nextAfter(InputOrderStatus status) {
		return this.steps.getOrDefault(status, List.of());
	}

}
