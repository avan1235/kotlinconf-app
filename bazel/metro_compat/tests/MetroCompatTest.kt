package org.jetbrains.kotlinconf.bazel.metrocompat.tests

import java.io.File
import java.nio.file.Files
import java.util.jar.JarFile
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.kotlinconf.bazel.metrocompat.adaptMetroJar

class MetroCompatTest {
    @Test
    fun `adapts the Metro compiler jar with shims and redirects moved Kotlin 2_5_20-dev symbols`() {
        val metroJar = File(checkNotNull(System.getProperty("metro.jar")))
        val shimsJar = File(checkNotNull(System.getProperty("shims.jar")))
        val outJar = Files.createTempFile("metro-adapted-", ".jar").toFile()
        try {
            adaptMetroJar(metroJar, shimsJar, outJar)
            JarFile(outJar).use { jar ->
                val names = jar.entries().asSequence().map { it.name }.toSet()
                assertFalse("org/jetbrains/kotlinconf/bazel/metrocompat/shims/DiagnosticFactory0Shim.class" in names)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/ConeTypeParameterShim.class" in names)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/SourceElementPositioningStrategiesShim.class" in names)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/FirDeclarationStatusShim.class" in names)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/FirTypeResolverShim.class" in names)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/DeepCopySymbolRemapperShim.class" in names)

                val compat6103Bytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/compat/k2520_dev_6103/CompatContextImpl.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertTrue("org/jetbrains/kotlin/diagnostics/DiagnosticFactory2DelegateProvider" in compat6103Bytes)
                assertFalse("org/jetbrains/kotlin/diagnostics/AbstractSourceElementPositioningStrategy" in compat6103Bytes)
                assertTrue("org/jetbrains/kotlin/diagnostics/PositioningStrategyKind" in compat6103Bytes)

                val diagnosticsBytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/fir/MetroDiagnostics.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertFalse("org/jetbrains/kotlin/diagnostics/SourceElementPositioningStrategies" in diagnosticsBytes)
                assertFalse("org/jetbrains/kotlin/diagnostics/AbstractSourceElementPositioningStrategy" in diagnosticsBytes)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/SourceElementPositioningStrategiesShim" in diagnosticsBytes)
                assertTrue("org/jetbrains/kotlin/diagnostics/PositioningStrategyKind" in diagnosticsBytes)

                val compat250Bytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/compat/k250/CompatContextImpl.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/FirDeclarationStatusShim" in compat250Bytes)

                val irGenBytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/ir/graph/SyntheticGraphGenerator.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertFalse("org/jetbrains/kotlin/ir/interpreter/UtilsKt" in irGenBytes)
                assertTrue("org/jetbrains/kotlin/ir/util/IrUtilsKt" in irGenBytes)

                val firReaderBytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/fir/FirTypeReader.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertFalse("org/jetbrains/kotlin/fir/symbols/ConeTypeParameterLookupTag" in firReaderBytes)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/ConeTypeParameterShim" in firReaderBytes)

                val firKtBytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/fir/FirKt.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertTrue("()Lorg/jetbrains/kotlin/fir/declarations/FirClassLikeDeclarationStatus;" in firKtBytes)
                assertTrue("()Lorg/jetbrains/kotlin/fir/declarations/FirCallableDeclarationStatus;" in firKtBytes)
                assertTrue("org/jetbrains/kotlinconf/bazel/metrocompat/shims/FirDeclarationStatusShim" in firKtBytes)

                val assistedGenBytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/fir/generators/AssistedFactoryFirGenerator.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertFalse("FirResolvedDeclarationStatusImpl" in assistedGenBytes)
                assertTrue("FirResolvedClassLikeDeclarationStatusImpl" in assistedGenBytes)

                val graphGenBytes = jar
                    .getInputStream(jar.getJarEntry("dev/zacsweers/metro/compiler/fir/generators/DependencyGraphFirGenerator.class"))
                    .use { it.readBytes() }
                    .decodeToString()
                assertFalse("FirResolvedDeclarationStatusImpl" in graphGenBytes)
                assertTrue("FirResolvedCallableDeclarationStatusImpl" in graphGenBytes)
            }
        } finally {
            outJar.delete()
        }
    }
}
