package lk.agritech.connect;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;

/**
 * Starts only the module of the test class's package and {@code shared}, which every
 * module may use (Spring Modulith), with a real PostGIS database and Valkey in throw-away
 * containers.
 * <p>
 * Put the test class in the module's package, for example
 * {@code lk.agritech.connect.farms}. Beans of other modules are not created, so a test
 * shows quickly when a module secretly needs another one. Events the module publishes can
 * be checked with Spring Modulith's {@code Scenario} or {@code AssertablePublishedEvents}
 * test parameters. See {@code docs/testing.md}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ApplicationModuleTest(extraIncludes = "shared")
@Import(TestcontainersConfiguration.class)
public @interface ModuleTest {

}
