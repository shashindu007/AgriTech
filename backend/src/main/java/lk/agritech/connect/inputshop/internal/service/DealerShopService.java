package lk.agritech.connect.inputshop.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.ApprovedDealer;
import lk.agritech.connect.inputshop.internal.repository.DealerShopQueries;
import lk.agritech.connect.inputshop.internal.repository.DealerShopQueries.Point;
import lk.agritech.connect.inputshop.internal.repository.DealerShopQueries.ShopRow;
import lk.agritech.connect.inputshop.internal.web.dto.BusinessResponse;
import lk.agritech.connect.inputshop.internal.web.dto.DealerShopResponse;
import lk.agritech.connect.inputshop.internal.web.dto.MyShopResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ShopDetails;
import lk.agritech.connect.inputshop.internal.web.dto.ShopPoint;
import lk.agritech.connect.shared.contact.PhoneNumber;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The shop of an agro-dealer (ATC-077). The dealer writes the public details; the
 * business name, the district and the approval come from the accounts module, because an
 * administrator checked them.
 */
@Service
public class DealerShopService {

	/** 6 decimals is about 10 cm, more than a phone can measure. */
	private static final int DECIMALS = 6;

	private final DealerShopQueries shops;

	private final AccountsApi accounts;

	private final MasterDataService lists;

	DealerShopService(DealerShopQueries shops, AccountsApi accounts, MasterDataService lists) {
		this.shops = shops;
		this.accounts = accounts;
		this.lists = lists;
	}

	/** The dealer's own shop, also when nothing is saved yet. */
	@Transactional(readOnly = true)
	public MyShopResponse mine(long dealerId) {
		return new MyShopResponse(business(dealerId).orElse(null), shop(dealerId).orElse(null));
	}

	/** Saves the public details: the first time as a new shop, later in its place. */
	@Transactional
	public MyShopResponse save(long dealerId, ShopDetails details) {
		ShopPoint place = details.location();
		this.shops.save(dealerId,
				new ShopRow(details.description(), details.address(), PhoneNumber.normalize(details.phone()),
						details.openingHours(),
						(place != null) ? new Point(rounded(place.latitude()), rounded(place.longitude())) : null));
		return mine(dealerId);
	}

	/**
	 * A shop as other users see it.
	 * @throws NotFoundException when there is no shop to show: nothing is saved, or the
	 * dealer is not approved or is suspended (404). The answer never says which
	 */
	@Transactional(readOnly = true)
	public DealerShopResponse find(long dealerId) {
		BusinessResponse business = business(dealerId).orElseThrow(DealerShopService::notFound);
		ShopDetails shop = shop(dealerId).orElseThrow(DealerShopService::notFound);
		return new DealerShopResponse(dealerId, business, shop);
	}

	private Optional<BusinessResponse> business(long dealerId) {
		return this.accounts.findApprovedDealer(dealerId).map(this::toResponse);
	}

	private BusinessResponse toResponse(ApprovedDealer dealer) {
		return new BusinessResponse(dealer.businessName(), this.lists.districtNames(dealer.districtId()));
	}

	private Optional<ShopDetails> shop(long dealerId) {
		return this.shops.find(dealerId).map(DealerShopService::toDetails);
	}

	private static ShopDetails toDetails(ShopRow row) {
		Point point = row.point();
		return new ShopDetails(row.description(), row.address(), row.phone(), row.openingHours(),
				(point != null) ? new ShopPoint(rounded(point.latitude()), rounded(point.longitude())) : null);
	}

	private static BigDecimal rounded(BigDecimal degrees) {
		return degrees.setScale(DECIMALS, RoundingMode.HALF_UP);
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Shop");
	}

}
