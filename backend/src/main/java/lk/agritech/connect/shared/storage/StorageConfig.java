package lk.agritech.connect.shared.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the R2 bucket when one is set, otherwise a folder on this computer. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FileProperties.class)
class StorageConfig {

	private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

	@Bean
	FileStorage fileStorage(FileProperties properties) {
		if (properties.r2().configured()) {
			log.info("Uploaded files are kept in R2");
			return new R2FileStorage(properties.r2());
		}
		log.warn("Uploaded files are kept in a local folder: fine on a laptop, but a server needs FILES_R2_BUCKET");
		return new LocalFileStorage(properties.localDirectory());
	}

}
