package lk.agritech.connect.crops.internal.repository;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads the quality grades (ATC-022) with plain SQL. */
@Repository
public class QualityGradeQueries {

	private final JdbcClient jdbc;

	QualityGradeQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The grades of one crop and the ones for all crops, by code. */
	public List<Grade> list(int cropId) {
		return this.jdbc.sql("""
				select id, code, description from quality_grades
				where crop_id = :cropId or crop_id is null
				order by code, id
				""")
			.param("cropId", cropId)
			.query((row, number) -> new Grade(row.getInt("id"), row.getString("code"), row.getString("description")))
			.list();
	}

	/** A quality grade. The description is null when there is none. */
	public record Grade(int id, String code, String description) {

	}

}
