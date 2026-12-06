package lk.agritech.connect.guidance.internal.repository;

import java.util.Arrays;
import java.util.stream.Collectors;

import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The fixed SQL text of the guidance queries stays in step with the Java enums. */
class GuidanceQueriesTests {

	@Test
	void theTopicOrderInTheSqlIsTheOrderOfTheEnum() {
		String fromEnum = Arrays.stream(GuidanceTopic.values())
			.map((topic) -> "'" + topic.name() + "'")
			.collect(Collectors.joining(", ", "array[", "]::varchar[]"));

		assertThat(GuidanceQueries.TOPIC_ORDER).isEqualTo(fromEnum);
	}

}
