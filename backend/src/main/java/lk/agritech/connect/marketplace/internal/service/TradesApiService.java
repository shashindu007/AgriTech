package lk.agritech.connect.marketplace.internal.service;

import java.util.Optional;

import lk.agritech.connect.marketplace.Trade;
import lk.agritech.connect.marketplace.TradesApi;
import lk.agritech.connect.marketplace.internal.repository.TradeQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Answers the administrator screens about offers and orders ({@link TradesApi}). */
@Service
@Transactional(readOnly = true)
class TradesApiService implements TradesApi {

	private final TradeQueries trades;

	TradesApiService(TradeQueries trades) {
		this.trades = trades;
	}

	@Override
	public Optional<Trade> findByOffer(long offerId) {
		return this.trades.findByOffer(offerId);
	}

	@Override
	public Optional<Trade> findByOrder(long orderId) {
		return this.trades.findByOrder(orderId);
	}

}
