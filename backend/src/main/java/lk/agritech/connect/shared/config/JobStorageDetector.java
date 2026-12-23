package lk.agritech.connect.shared.config;

import java.util.Set;

import org.jobrunr.storage.StorageProvider;

import org.springframework.boot.sql.init.dependency.AbstractBeansOfTypeDependsOnDatabaseInitializationDetector;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitializationDetector;

/**
 * Makes JobRunr wait for Flyway (ATC-034). JobRunr checks at the start that its tables
 * exist, and Flyway creates them. Without this class the order would be luck.
 * <p>
 * Spring Boot finds it through {@code META-INF/spring.factories}.
 */
class JobStorageDetector extends AbstractBeansOfTypeDependsOnDatabaseInitializationDetector
		implements DependsOnDatabaseInitializationDetector {

	@Override
	protected Set<Class<?>> getDependsOnDatabaseInitializationBeanTypes() {
		return Set.of(StorageProvider.class);
	}

}
