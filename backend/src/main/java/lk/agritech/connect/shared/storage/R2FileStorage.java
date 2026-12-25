package lk.agritech.connect.shared.storage;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/**
 * Keeps files in a private Cloudflare R2 bucket, which understands the Amazon S3
 * protocol. Links are signed by us and checked by R2, so photos do not pass through our
 * server again.
 */
class R2FileStorage implements FileStorage, AutoCloseable {

	/** R2 has one region, called "auto". */
	private static final Region REGION = Region.of("auto");

	/** An upload waits for this, so a storage that hangs must not hold it for long. */
	private static final Duration TIMEOUT = Duration.ofSeconds(20);

	private final String bucket;

	private final S3Client client;

	private final S3Presigner presigner;

	R2FileStorage(FileProperties.R2 settings) {
		Assert.isTrue(
				StringUtils.hasText(settings.endpoint()) && StringUtils.hasText(settings.accessKeyId())
						&& StringUtils.hasText(settings.secretAccessKey()),
				"FILES_R2_BUCKET is set, so FILES_R2_ENDPOINT, FILES_R2_ACCESS_KEY_ID and "
						+ "FILES_R2_SECRET_ACCESS_KEY are needed too (docs/uploads.md)");
		URI endpoint = URI.create(settings.endpoint());
		StaticCredentialsProvider credentials = StaticCredentialsProvider
			.create(AwsBasicCredentials.create(settings.accessKeyId(), settings.secretAccessKey()));
		S3Configuration forR2 = S3Configuration.builder()
			.pathStyleAccessEnabled(true)
			// Send the photo as it is, not in signed pieces, which only Amazon takes
			// apart
			.chunkedEncodingEnabled(false)
			.build();
		this.bucket = settings.bucket();
		this.client = S3Client.builder()
			.endpointOverride(endpoint)
			.region(REGION)
			.credentialsProvider(credentials)
			.serviceConfiguration(forR2)
			// The newer S3 checksums are not all understood by other S3 services
			.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
			.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
			.httpClientBuilder(UrlConnectionHttpClient.builder())
			.overrideConfiguration((override) -> override.apiCallTimeout(TIMEOUT))
			.build();
		this.presigner = S3Presigner.builder()
			.endpointOverride(endpoint)
			.region(REGION)
			.credentialsProvider(credentials)
			.serviceConfiguration(forR2)
			.build();
	}

	@Override
	public void store(String key, String contentType, byte[] content) {
		this.client.putObject((put) -> put.bucket(this.bucket).key(key).contentType(contentType),
				RequestBody.fromBytes(content));
	}

	@Override
	public void delete(String key) {
		this.client.deleteObject((delete) -> delete.bucket(this.bucket).key(key));
	}

	@Override
	public String link(String key, Instant expiresAt) {
		return this.presigner
			.presignGetObject((presign) -> presign.signatureDuration(Duration.between(Instant.now(), expiresAt))
				.getObjectRequest((get) -> get.bucket(this.bucket).key(key)))
			.url()
			.toString();
	}

	@Override
	public void close() {
		this.client.close();
		this.presigner.close();
	}

}
