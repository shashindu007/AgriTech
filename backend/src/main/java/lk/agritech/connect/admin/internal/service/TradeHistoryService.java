package lk.agritech.connect.admin.internal.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.admin.internal.web.dto.TradeHistoryResponse;
import lk.agritech.connect.admin.internal.web.dto.TradeHistoryResponse.Trader;
import lk.agritech.connect.marketplace.Trade;
import lk.agritech.connect.marketplace.TradesApi;
import lk.agritech.connect.shared.audit.AuditHistory;
import lk.agritech.connect.shared.audit.AuditRecord;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything that happened to an offer and its order, in one line of time (ATC-075), for
 * example to settle a dispute. Only administrators may read it: it names both sides.
 */
@Service
@Transactional(readOnly = true)
public class TradeHistoryService {

	private final TradesApi trades;

	private final AuditHistory history;

	private final AuditEntries entries;

	private final AccountsApi accounts;

	TradeHistoryService(TradesApi trades, AuditHistory history, AuditEntries entries, AccountsApi accounts) {
		this.trades = trades;
		this.history = history;
		this.entries = entries;
		this.accounts = accounts;
	}

	/**
	 * @throws NotFoundException when there is no such offer (404)
	 */
	public TradeHistoryResponse ofOffer(long offerId) {
		return toResponse(this.trades.findByOffer(offerId).orElseThrow(() -> new NotFoundException("Offer")));
	}

	/**
	 * @throws NotFoundException when there is no such order (404)
	 */
	public TradeHistoryResponse ofOrder(long orderId) {
		return toResponse(this.trades.findByOrder(orderId).orElseThrow(() -> new NotFoundException("Order")));
	}

	private TradeHistoryResponse toResponse(Trade trade) {
		Map<Long, String> names = this.accounts.findNames(List.of(trade.farmerId(), trade.buyerId()));
		return new TradeHistoryResponse(trade.offerId(), trade.offerStatus(), trade.orderId(), trade.orderStatus(),
				trade.listingId(), trade.crop(), trade.unit(),
				new Trader(trade.farmerId(), names.get(trade.farmerId())),
				new Trader(trade.buyerId(), names.get(trade.buyerId())), this.entries.withNames(changesOf(trade)));
	}

	/** A higher ID is a later change, also between the two tables. */
	private List<AuditRecord> changesOf(Trade trade) {
		Stream<AuditRecord> ofOffer = this.history.of(Trade.OFFERS, trade.offerId()).stream();
		Stream<AuditRecord> ofOrder = (trade.orderId() != null)
				? this.history.of(Trade.ORDERS, trade.orderId()).stream() : Stream.empty();
		return Stream.concat(ofOffer, ofOrder).sorted(Comparator.comparingLong(AuditRecord::id)).toList();
	}

}
