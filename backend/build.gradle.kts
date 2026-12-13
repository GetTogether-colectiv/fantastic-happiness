plugins {
	java
	id("org.springframework.boot") version "4.1.2"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.gettogether"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

extra["springModulithVersion"] = "2.1.1"
extra["springAiVersion"] = "2.0.3"
val jjwtVersion = "0.13.0"

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-websocket")
	implementation("org.springframework.modulith:spring-modulith-observability-api")
	implementation("org.springframework.modulith:spring-modulith-starter-core")
	implementation("org.springframework.modulith:spring-modulith-starter-jdbc")
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.0")
	implementation("org.springframework.ai:spring-ai-client-chat")
	implementation("org.springframework.ai:spring-ai-google-genai")
	implementation("org.springframework.ai:spring-ai-ollama")
	implementation("io.jsonwebtoken:jjwt-api:$jjwtVersion")
	runtimeOnly("io.jsonwebtoken:jjwt-impl:$jjwtVersion")
	runtimeOnly("io.jsonwebtoken:jjwt-jackson:$jjwtVersion")
	runtimeOnly("org.postgresql:postgresql")
	runtimeOnly("org.springframework.modulith:spring-modulith-actuator")
	runtimeOnly("org.springframework.modulith:spring-modulith-observability-core")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-websocket-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.springframework.modulith:spring-modulith-starter-test")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencyManagement {
	imports {
		mavenBom("org.springframework.modulith:spring-modulith-bom:${property("springModulithVersion")}")
		mavenBom("org.springframework.ai:spring-ai-bom:${property("springAiVersion")}")
	}
}

tasks.withType<Test> {
	useJUnitPlatform()
}

// Rebuilds the demo data (the generated blocks of database/01..07; the demo photos in uploads/ are committed) from
// database/tools/generate_seed.py. The output is identical on every run and is committed, so a machine without
// Python only skips this step.
val python: String? by lazy {
	listOf("python3", "python").firstOrNull { name ->
		runCatching {
			val probe = ProcessBuilder(name, "--version").redirectErrorStream(true).start()
			probe.inputStream.bufferedReader().readText().startsWith("Python ") && probe.waitFor() == 0
		}.getOrDefault(false)
	}
}

val generateDemoData = tasks.register<Exec>("generateDemoData") {
	group = "database"
	description = "Generates the demo data scripts with database/tools/generate_seed.py"
	val repositoryRoot = rootDir.parentFile
	workingDir = repositoryRoot
	onlyIf {
		(python != null).also { found -> if (!found) logger.warn("Python was not found: keeping the committed demo data.") }
	}
	doFirst {
		commandLine(python!!, File(repositoryRoot, "database/tools/generate_seed.py").path)
	}
}

tasks.named("bootRun") {
	dependsOn(generateDemoData)
}

tasks.withType<Test> {
	dependsOn(generateDemoData)
}
