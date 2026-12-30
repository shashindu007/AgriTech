package lk.agritech.connect.inputshop.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.ApprovedDealer;
import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderKind;
import lk.agritech.connect.inputshop.internal.domain.InputOrderPlaced;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;
import lk.agritech.connect.inputshop.internal.repository.PlacedOrderQueries;
import lk.agritech.connect.inputshop.internal.repository.PlacedOrderQueries.Offer;
import lk.agritech.connect.inputshop.internal.repository.PlacedOrderQueries.PlacedRow;
import lk.agritech.connect.inputshop.internal.repository.ProductSearchQueries.FoundProduct;
import lk.agritech.connect.inputshop.internal.web.dto.PlaceOrderRequest;
import lk.agritech.connect.inputshop.internal.web.dto.PlacedOrderResponse;
import lk.agritech.connect.inputshop.internal.web.dto.PlacedOrderResponse.OrderDealer;
import lk.agritech.connect.inputshop.internal.web.dto.PlacedOrdersResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer orders supplies or asks a dealer about them (ATC-082). The dealer handles it
 * after that (ATC-083). The stock does not change with an order: the dealer does that.
 */
@Service
public class PlacedOrderService {

	/** The biggest total the database can keep. */
	private static final BigDecimal MAX_TOTAL = new BigDecimal("999999999999.99");

	private final PlacedOrderQueries orders;

	private final InputOrderResponses responses;

	private final ProductSearchService products;

	private final AccountsApi accounts;

	private final ApplicationEventPublisher events;

	PlacedOrderService(PlacedOrderQueries orders, InputOrderResponses responses, ProductSearchService products,
			AccountsApi accounts, ApplicationEventPublisher events) {
		this.orders = orders;
		this.responses = responses;
		this.products = products;
		this.accounts = accounts;
		this.events = events;
	}

	/**
	 * Sends an order or enquiry. The dealer is told about it.
	 * @throws InvalidInputException when something is missing for this kind (400)
	 * @throws NotFoundException when farmers cannot see the product now (404)
	 * @throws ApiException when it is the farmer's own product, or the price is not the
	 * one the farmer saw (409)
	 * @throws ConflictException when there are fewer packages in stock (409)
	 */
	@Transactional
	public PlacedOrderResponse place(long farmerId, PlaceOrderRequest request) {
		check(request);
		FoundProduct product = this.products.findVisible(request.productId());
		if (product.dealerId() == farmerId) {
			throw new ApiException(ErrorCode.OWN_LISTING, "This is your own product, so you cannot order it.");
		}
		Offer offer = this.orders.lockProduct(product.id()).orElseThrow(() -> new NotFoundException("Product"));
		boolean order = request.kind() == InputOrderKind.ORDER;
		BigDecimal total = order ? total(request, offer) : null;
		long orderId = this.orders.insert(farmerId, product.dealerId(), request, offer.price(), total);
		this.events.publishEvent(new InputOrderPlaced(
				new InputOrder(orderId, product.dealerId(), farmerId, request.kind(), InputOrderStatus.NEW),
				product.id(), product.name(), order ? request.quantity() : null, total));
		return find(orderId, farmerId);
	}

	/** One page of the farmer's orders and enquiries, the newest first. */
	@Transactional(readOnly = true)
	public PlacedOrdersResponse findMine(long farmerId, int page, int size) {
		long totalItems = this.orders.count(farmerId);
		List<PlacedRow> rows = this.orders.findPage(farmerId, size, (long) page * size);
		return new PlacedOrdersResponse(toResponses(rows), page, size, totalItems,
				(int) ((totalItems + size - 1) / size));
	}

	/**
	 * One order or enquiry.
	 * @throws NotFoundException when it is not this farmer's (404)
	 */
	@Transactional(readOnly = true)
	public PlacedOrderResponse find(long orderId, long farmerId) {
		PlacedRow row = this.orders.find(orderId, farmerId).orElseThrow(() -> new NotFoundException("Order"));
		return toResponses(List.of(row)).get(0);
	}

	/**
	 * An order and an enquiry need different fields, and refuse the ones of the other.
	 */
	private static void check(PlaceOrderRequest request) {
		List<InvalidField> errors = new ArrayList<>();
		if (request.kind() == InputOrderKind.ORDER) {
			require(request.quantity(), "quantity", "Enter how many packages you want.", errors);
			require(request.seenPriceLkr(), "seenPriceLkr", "Send the price you see.", errors);
			require(request.collection(), "collection", "Choose how you would like to get it.", errors);
		}
		else {
			require(request.message(), "message", "Write your question.", errors);
			if (request.quantity() != null || request.collection() != null) {
				errors.add(new InvalidField("kind", "An enquiry has no quantity and no collection."));
			}
		}
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	private static void require(Object value, String field, String message, List<InvalidField> errors) {
		if (value == null) {
			errors.add(new InvalidField(field, message));
		}
	}

	private static BigDecimal total(PlaceOrderRequest request, Offer offer) {
		if (offer.price().compareTo(request.seenPriceLkr()) != 0) {
			throw new ApiException(ErrorCode.PRICE_CHANGED,
					"The dealer changed the price. Look at the new price, then order again.");
		}
		// The number in stock is only for the dealer, so the message does not say it
		if (request.quantity() > offer.stock()) {
			throw new ConflictException("The dealer does not have this many packages. Order fewer.");
		}
		BigDecimal total = offer.price().multiply(BigDecimal.valueOf(request.quantity()));
		if (total.compareTo(MAX_TOTAL) > 0) {
			throw new InvalidInputException(List.of(new InvalidField("quantity", "Order fewer packages.")));
		}
		return total;
	}

	private List<PlacedOrderResponse> toResponses(List<PlacedRow> rows) {
		Map<Long, ApprovedDealer> dealers = this.accounts
			.findApprovedDealers(rows.stream().map((row) -> row.row().order().dealerId()).collect(Collectors.toSet()));
		List<ReceivedOrderResponse> orders = this.responses.of(rows.stream().map(PlacedRow::row).toList());
		List<PlacedOrderResponse> result = new ArrayList<>();
		for (int i = 0; i < rows.size(); i++) {
			long dealerId = rows.get(i).row().order().dealerId();
			ApprovedDealer dealer = dealers.get(dealerId);
			result.add(new PlacedOrderResponse(orders.get(i), new OrderDealer(dealerId,
					(dealer != null) ? dealer.businessName() : null, dealer != null && rows.get(i).hasShop())));
		}
		return result;
	}

}
