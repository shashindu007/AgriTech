package lk.agritech.connect.shared.logging;

import lk.agritech.connect.shared.privacy.PersonalData;

import org.springframework.boot.json.JsonWriter.Members;
import org.springframework.boot.json.JsonWriter.ValueProcessor;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;

/**
 * Runs {@link PersonalData#scrub} on every text value of a JSON log line (message, stack
 * trace, request id) before it is written, so no phone, email or exact location reaches
 * the logs. Spring Boot creates it from {@code logging.structured.json.customizer}.
 */
public class PersonalDataLogCustomizer implements StructuredLoggingJsonMembersCustomizer<Object> {

	@Override
	public void customize(Members<Object> members) {
		members.applyingValueProcessor(ValueProcessor.of(String.class, PersonalData::scrub));
	}

}
