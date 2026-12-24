import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins { kotlin("jvm") }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
dependencies { implementation(project(":core")) }
// Un solo archivo que se abre con doble clic en cualquier computadora con Java 17 o más nuevo.
tasks.jar {
    archiveFileName.set("Nimbo-compu.jar")
    manifest { attributes("Main-Class" to "com.lalocf.nimbo.escritorio.MainKt") }
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith("jar") }.map { zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/versions/**", "module-info.class")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
