package lk.agritech.connect.accounts.internal.repository;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** What users share (ATC-006), with plain SQL. No row means nothing is shared. */
@Repository
public class PrivacyQueries {

	private static final String FIND = """
			select share_name, share_phone, share_email, share_village from privacy_settings where user_id = :userId
			""";

	private static final String SAVE = """
			insert into privacy_settings (user_id, share_name, share_phone, share_email, share_village)
			values (:userId, :name, :phone, :email, :village)
			on conflict (user_id) do update
			set share_name = excluded.share_name, share_phone = excluded.share_phone,
			    share_email = excluded.share_email, share_village = excluded.share_village, updated_at = now()
			""";

	/**
	 * The contact details of an active account and what of them it shares. The phone
	 * comes from whichever profile the user has.
	 */
	private static final String CONTACT = """
			select u.full_name, u.email, f.village,
			       coalesce(f.contact_phone, b.contact_phone, d.contact_phone, o.contact_phone) as phone,
			       coalesce(p.share_name, false) as share_name, coalesce(p.share_phone, false) as share_phone,
			       coalesce(p.share_email, false) as share_email, coalesce(p.share_village, false) as share_village
			from users u
			left join farmer_profiles f on f.user_id = u.id
			left join buyer_profiles b on b.user_id = u.id
			left join dealer_profiles d on d.user_id = u.id
			left join officer_profiles o on o.user_id = u.id
			left join privacy_settings p on p.user_id = u.id
			where u.id = :userId and u.status = 'ACTIVE'
			""";

	private final JdbcClient jdbc;

	PrivacyQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The choices of the user; all false when nothing was saved. */
	public Sharing find(long userId) {
		return this.jdbc.sql(FIND)
			.param("userId", userId)
			.query((row, number) -> new Sharing(row.getBoolean("share_name"), row.getBoolean("share_phone"),
					row.getBoolean("share_email"), row.getBoolean("share_village")))
			.optional()
			.orElse(Sharing.NOTHING);
	}

	public void save(long userId, Sharing sharing) {
		this.jdbc.sql(SAVE)
			.param("userId", userId)
			.param("name", sharing.name())
			.param("phone", sharing.phone())
			.param("email", sharing.email())
			.param("village", sharing.village())
			.update();
	}

	public Optional<ContactRow> contact(long userId) {
		return this.jdbc.sql(CONTACT)
			.param("userId", userId)
			.query((row, number) -> new ContactRow(row.getString("full_name"), row.getString("phone"),
					row.getString("email"), row.getString("village"),
					new Sharing(row.getBoolean("share_name"), row.getBoolean("share_phone"),
							row.getBoolean("share_email"), row.getBoolean("share_village"))))
			.optional();
	}

	/** What a user shares; each is false until the user chooses it. */
	public record Sharing(boolean name, boolean phone, boolean email, boolean village) {

		public static final Sharing NOTHING = new Sharing(false, false, false, false);

	}

	/** All contact details of a user, with what of them may be shown. */
	public record ContactRow(String name, String phone, String email, String village, Sharing sharing) {

		/** Never prints the contact details, for example in a log line. */
		@Override
		public String toString() {
			return "ContactRow[sharing=" + this.sharing + "]";
		}

	}

}
