package lk.agritech.connect.inputshop.internal.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * An order or enquiry, as far as its rules need it (ATC-083).
 *
 * @param farmerId who sent it
 */
public record InputOrder(long id, long dealerId, long farmerId, InputOrderKind kind, InputOrderStatus status) {

	/** What the dealer can choose now, the normal next step first. */
	public List<InputOrderStatus> nextStatuses() {
		return this.kind.nextAfter(this.status);
	}

	/**
	 * Takes a step.
	 * @return what happened; empty when the step is not possible now, or the order is not
	 * any more as the dealer saw it
	 */
	public Optional<InputOrderStatusChanged> change(InputOrderStatusChange change, Instant now) {
		if (this.status != change.seen() || !nextStatuses().contains(change.next())) {
			return Optional.empty();
		}
		return Optional.of(new InputOrderStatusChanged(this, change.next(), change.reason(), now));
	}

}
