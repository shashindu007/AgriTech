package lk.agritech.connect;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Starts the whole application with a real PostGIS database and Valkey in throw-away
 * containers.
 * <p>
 * Use it for tests that need the database, transactions or several modules together.
 * Every test class with exactly this annotation shares one cached Spring context, so the
 * containers start only once per build. For a test of one module alone, use
 * {@link ModuleTest}. For pure business rules, write a plain JUnit test without Spring.
 * See {@code docs/testing.md}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@SpringBootTest
@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {

}
