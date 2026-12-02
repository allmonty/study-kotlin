package dev.study.arena

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import org.junit.jupiter.api.Test

class HexagonalTest {
    private val classes =
        ClassFileImporter()
            .withImportOption(ImportOption.DoNotIncludeTests())
            .importPackages("dev.study.arena")

    private val adapters =
        arrayOf("..internal.web..", "..internal.memory..", "..internal.postgres..", "..internal.worker..")

    @Test
    fun `domain is plain kotlin`() {
        noClasses()
            .that()
            .resideInAnyPackage("..internal.domain..", "dev.study.arena.monsters", "dev.study.arena.battles")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "java.sql..", "javax.sql..", *adapters)
            .check(classes)
    }

    @Test
    fun `ports and services do not depend on adapters`() {
        noClasses()
            .that()
            .resideInAnyPackage("dev.study.arena.monsters.internal", "dev.study.arena.battles.internal")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(*adapters)
            .check(classes)
    }
}
