package org.jetbrains.kotlinconf.bazel.metrocompat

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream

private const val SHIM_PKG = "org/jetbrains/kotlinconf/bazel/metrocompat/shims"

private val DIAGNOSTIC_UTF8_MAP = mapOf(
    "org/jetbrains/kotlin/diagnostics/DiagnosticFactory0DelegateProvider" to "$SHIM_PKG/DiagnosticFactory0Shim",
    "Lorg/jetbrains/kotlin/diagnostics/DiagnosticFactory0DelegateProvider;" to "L$SHIM_PKG/DiagnosticFactory0Shim;",
    "org/jetbrains/kotlin/diagnostics/DiagnosticFactory1DelegateProvider" to "$SHIM_PKG/DiagnosticFactory1Shim",
    "Lorg/jetbrains/kotlin/diagnostics/DiagnosticFactory1DelegateProvider;" to "L$SHIM_PKG/DiagnosticFactory1Shim;",
    "org/jetbrains/kotlin/diagnostics/DiagnosticFactory2DelegateProvider" to "$SHIM_PKG/DiagnosticFactory2Shim",
    "Lorg/jetbrains/kotlin/diagnostics/DiagnosticFactory2DelegateProvider;" to "L$SHIM_PKG/DiagnosticFactory2Shim;",
)

private val IR_INTERPRETER_UTF8_MAP = mapOf(
    "org/jetbrains/kotlin/ir/interpreter/UtilsKt" to "org/jetbrains/kotlin/ir/util/IrUtilsKt",
)

private val POSITIONING_UTF8_SUBSTRINGS = listOf(
    "org/jetbrains/kotlin/diagnostics/SourceElementPositioningStrategies" to
        "$SHIM_PKG/SourceElementPositioningStrategiesShim",
    "org/jetbrains/kotlin/diagnostics/SourceElementPositioningStrategy" to
        "org/jetbrains/kotlin/diagnostics/PositioningStrategyKind",
    "org/jetbrains/kotlin/diagnostics/AbstractSourceElementPositioningStrategy" to
        "org/jetbrains/kotlin/diagnostics/PositioningStrategyKind",
)

private val DEEP_COPY_REMAPPER_UTF8_SUBSTRINGS = listOf(
    "org/jetbrains/kotlin/ir/util/DeepCopySymbolRemapper" to
        "$SHIM_PKG/DeepCopySymbolRemapperShim",
    "org/jetbrains/kotlin/ir/util/DescriptorsRemapper" to
        "java/lang/Object",
)

private val FIR_CLASS_LIKE_SYMBOL_OWNERS = setOf(
    "org/jetbrains/kotlin/fir/symbols/impl/FirClassLikeSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirClassSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirRegularClassSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirAnonymousObjectSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirTypeAliasSymbol",
)

private val FIR_CALLABLE_SYMBOL_OWNERS = setOf(
    "org/jetbrains/kotlin/fir/symbols/impl/FirCallableSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirFunctionSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirNamedFunctionSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirConstructorSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirPropertySymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirVariableSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirFieldSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirBackingFieldSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirValueParameterSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirPropertyAccessorSymbol",
    "org/jetbrains/kotlin/fir/symbols/impl/FirEnumEntrySymbol",
)

private const val OLD_RAW_STATUS_DESC = "()Lorg/jetbrains/kotlin/fir/declarations/FirDeclarationStatus;"
private const val OLD_RESOLVED_STATUS_DESC = "()Lorg/jetbrains/kotlin/fir/declarations/FirResolvedDeclarationStatus;"
private const val NEW_CLASS_RAW_STATUS_DESC =
    "()Lorg/jetbrains/kotlin/fir/declarations/FirClassLikeDeclarationStatus;"
private const val NEW_CLASS_RESOLVED_STATUS_DESC =
    "()Lorg/jetbrains/kotlin/fir/declarations/FirResolvedClassLikeDeclarationStatus;"
private const val NEW_CALLABLE_RAW_STATUS_DESC =
    "()Lorg/jetbrains/kotlin/fir/declarations/FirCallableDeclarationStatus;"
private const val NEW_CALLABLE_RESOLVED_STATUS_DESC =
    "()Lorg/jetbrains/kotlin/fir/declarations/FirResolvedCallableDeclarationStatus;"

private const val STATUS_SHIM = "$SHIM_PKG/FirDeclarationStatusShim"
private const val STATUS_OWNER = "org/jetbrains/kotlin/fir/declarations/FirDeclarationStatus"
private const val RESOLVED_STATUS_OWNER = "org/jetbrains/kotlin/fir/declarations/FirResolvedDeclarationStatus"
private val MOVED_STATUS_GETTERS = setOf(
    "isCompanion",
    "isInner",
    "isConst",
    "isLateInit",
    "isOperator",
    "isOverride",
    "isSuspend",
    "isInline",
)
private const val STATUS_SHIM_GETTER_DESC = "(L$STATUS_OWNER;)Z"
private const val OLD_UTILS_COPY_DEFAULT_DESC =
    "(Lorg/jetbrains/kotlin/fir/declarations/FirDeclarationStatus;Lorg/jetbrains/kotlin/descriptors/Visibility;Lorg/jetbrains/kotlin/descriptors/Modality;ZZZZZZZZZZZZZZZZZZZZZLorg/jetbrains/kotlin/resolve/ReturnValueStatus;ILjava/lang/Object;)Lorg/jetbrains/kotlin/fir/declarations/FirDeclarationStatus;"

private const val TYPE_RESOLVER_OWNER = "org/jetbrains/kotlin/fir/resolve/FirTypeResolver"
private const val TYPE_RESOLVER_SHIM = "$SHIM_PKG/FirTypeResolverShim"
private const val OLD_RESOLVE_TYPE_DESC =
    "(Lorg/jetbrains/kotlin/fir/types/FirTypeRef;Lorg/jetbrains/kotlin/fir/resolve/TypeResolutionConfiguration;ZZZLorg/jetbrains/kotlin/fir/resolve/SupertypeSupplier;Z)Lorg/jetbrains/kotlin/fir/resolve/FirTypeResolutionResult;"
private const val SHIM_RESOLVE_TYPE_DESC =
    "(L$TYPE_RESOLVER_OWNER;Lorg/jetbrains/kotlin/fir/types/FirTypeRef;Lorg/jetbrains/kotlin/fir/resolve/TypeResolutionConfiguration;ZZZLorg/jetbrains/kotlin/fir/resolve/SupertypeSupplier;Z)Lorg/jetbrains/kotlin/fir/resolve/FirTypeResolutionResult;"

private const val OLD_LOOKUP_TAG = "org/jetbrains/kotlin/fir/symbols/ConeTypeParameterLookupTag"
private const val NEW_LOOKUP_TAG = "org/jetbrains/kotlin/fir/types/ConeTypeParameterLookupTag"
private const val CONE_SHIM = "$SHIM_PKG/ConeTypeParameterShim"
private const val TYPE_PARAM_SYMBOL_DESC = "()Lorg/jetbrains/kotlin/fir/symbols/impl/FirTypeParameterSymbol;"
private const val SHIM_TYPE_PARAM_SYMBOL_DESC =
    "(L$NEW_LOOKUP_TAG;)Lorg/jetbrains/kotlin/fir/symbols/impl/FirTypeParameterSymbol;"

private const val DOS_EPOCH_MS = 315532800000L // 1980-01-01T00:00:00Z, reproducible jar entry mtime

/**
 * Copies [inputJar] to [outputJar], rewriting Metro 1.6.0 class files whose FIR/IR/diagnostic
 * targets moved in Kotlin 2.5.20-dev-7220 and appending the shim classes from [shimsJar].
 */
fun adaptMetroJar(inputJar: File, shimsJar: File, outputJar: File) {
    val rewritten = mutableSetOf<String>()
    var positioningRewrittenClasses = 0
    var statusRewrittenClasses = 0
    var statusGetterRewrittenClasses = 0
    var deepCopyRemapperRewrittenClasses = 0
    outputJar.parentFile?.mkdirs()
    JarFile(inputJar).use { src ->
        JarFile(shimsJar).use { shims ->
            JarOutputStream(outputJar.outputStream().buffered()).use { out ->
                val seen = HashSet<String>()
                for (entry in src.entries()) {
                    if (isSignatureFile(entry.name)) continue
                    seen.add(entry.name)
                    val raw = src.getInputStream(entry).use { it.readBytes() }
                    val classRewritten = when (entry.name) {
                        "dev/zacsweers/metro/compiler/fir/MetroDiagnostics.class",
                        "dev/zacsweers/metro/compiler/circuit/CircuitDiagnostics.class",
                        -> {
                            rewritten.add(entry.name)
                            rewriteConstantPoolUtf8(raw, DIAGNOSTIC_UTF8_MAP)
                        }
                        "dev/zacsweers/metro/compiler/ir/graph/SyntheticGraphGenerator.class" -> {
                            rewritten.add(entry.name)
                            rewriteConstantPoolUtf8(raw, IR_INTERPRETER_UTF8_MAP)
                        }
                        "dev/zacsweers/metro/compiler/fir/FirTypeReader.class" -> {
                            rewritten.add(entry.name)
                            rewriteFirTypeReader(raw)
                        }
                        "dev/zacsweers/metro/compiler/fir/generators/AssistedFactoryFirGenerator.class" -> {
                            rewritten.add(entry.name)
                            rewriteConstantPoolUtf8Substrings(
                                raw,
                                listOf(
                                    "org/jetbrains/kotlin/fir/declarations/impl/FirResolvedDeclarationStatusImpl" to
                                        "org/jetbrains/kotlin/fir/declarations/impl/FirResolvedClassLikeDeclarationStatusImpl",
                                ),
                            )
                        }
                        "dev/zacsweers/metro/compiler/fir/generators/DependencyGraphFirGenerator.class",
                        "dev/zacsweers/metro/compiler/fir/generators/InjectedClassFirGenerator.class",
                        -> {
                            rewritten.add(entry.name)
                            rewriteConstantPoolUtf8Substrings(
                                raw,
                                listOf(
                                    "org/jetbrains/kotlin/fir/declarations/impl/FirResolvedDeclarationStatusImpl" to
                                        "org/jetbrains/kotlin/fir/declarations/impl/FirResolvedCallableDeclarationStatusImpl",
                                ),
                            )
                        }
                        "dev/zacsweers/metro/compiler/compat/k250_dev_6460/CompatContextImpl.class" -> {
                            rewritten.add(entry.name)
                            rewriteK250CompatContext6460(raw)
                        }
                        "dev/zacsweers/metro/compiler/compat/k250_dev_7307/CompanionBlockMetadataRegistrar.class" -> {
                            rewritten.add(entry.name)
                            rewriteConstantPoolUtf8Substrings(
                                raw,
                                listOf(
                                    "org/jetbrains/kotlin/fir/declarations/impl/FirDeclarationStatusImpl" to
                                        "org/jetbrains/kotlin/fir/declarations/impl/FirCallableDeclarationStatusImpl",
                                ),
                            )
                        }
                        "dev/zacsweers/metro/compiler/compat/k250_dev_10106/CompatContextImpl.class" -> {
                            rewritten.add(entry.name)
                            rewriteK250CompatContext10106(raw)
                        }
                        "dev/zacsweers/metro/compiler/fir/MetroFirTypeResolver\$ExternalMetroFirTypeResolver.class",
                        "dev/zacsweers/metro/compiler/fir/MetroFirTypeResolver\$LocalMetroFirTypeResolver.class",
                        -> {
                            rewritten.add(entry.name)
                            rewriteFirTypeResolverCall(raw)
                        }
                        else -> raw
                    }
                    val transformed = if (entry.name.endsWith(".class")) {
                        val afterPositioning = rewriteConstantPoolUtf8SubstringsIfPresent(
                            classRewritten,
                            POSITIONING_UTF8_SUBSTRINGS,
                        )
                        if (afterPositioning !== classRewritten) {
                            positioningRewrittenClasses++
                        }
                        val afterStatus = rewriteFirSymbolStatusReturnTypesIfPresent(afterPositioning)
                        if (afterStatus !== afterPositioning) {
                            statusRewrittenClasses++
                        }
                        val afterStatusGetters = rewriteFirDeclarationStatusGettersIfPresent(afterStatus)
                        if (afterStatusGetters !== afterStatus) {
                            statusGetterRewrittenClasses++
                        }
                        val afterDeepCopy = rewriteConstantPoolUtf8SubstringsIfPresent(
                            afterStatusGetters,
                            DEEP_COPY_REMAPPER_UTF8_SUBSTRINGS,
                        )
                        if (afterDeepCopy !== afterStatusGetters) {
                            deepCopyRemapperRewrittenClasses++
                        }
                        afterDeepCopy
                    } else {
                        classRewritten
                    }
                    writeJarEntry(out, entry.name, transformed, entry.isDirectory)
                }
                for (entry in shims.entries()) {
                    if (entry.isDirectory || !entry.name.startsWith("$SHIM_PKG/") || !seen.add(entry.name)) continue
                    val bytes = shims.getInputStream(entry).use { it.readBytes() }
                    writeJarEntry(out, entry.name, bytes, isDirectory = false)
                }
            }
        }
    }
    val expected = setOf(
        "dev/zacsweers/metro/compiler/fir/MetroDiagnostics.class",
        "dev/zacsweers/metro/compiler/circuit/CircuitDiagnostics.class",
        "dev/zacsweers/metro/compiler/ir/graph/SyntheticGraphGenerator.class",
        "dev/zacsweers/metro/compiler/fir/FirTypeReader.class",
        "dev/zacsweers/metro/compiler/fir/generators/AssistedFactoryFirGenerator.class",
        "dev/zacsweers/metro/compiler/fir/generators/DependencyGraphFirGenerator.class",
        "dev/zacsweers/metro/compiler/fir/generators/InjectedClassFirGenerator.class",
        "dev/zacsweers/metro/compiler/compat/k250_dev_6460/CompatContextImpl.class",
        "dev/zacsweers/metro/compiler/compat/k250_dev_7307/CompanionBlockMetadataRegistrar.class",
        "dev/zacsweers/metro/compiler/compat/k250_dev_10106/CompatContextImpl.class",
        "dev/zacsweers/metro/compiler/fir/MetroFirTypeResolver\$ExternalMetroFirTypeResolver.class",
        "dev/zacsweers/metro/compiler/fir/MetroFirTypeResolver\$LocalMetroFirTypeResolver.class",
    )
    require(rewritten == expected) {
        "expected to rewrite $expected in ${inputJar.name}, actually rewrote $rewritten"
    }
    require(positioningRewrittenClasses > 0) {
        "expected positioning strategy rewrites in ${inputJar.name}, actually rewrote 0 classes"
    }
    require(statusRewrittenClasses > 0) {
        "expected FIR symbol status return-type rewrites in ${inputJar.name}, actually rewrote 0 classes"
    }
    require(statusGetterRewrittenClasses > 0) {
        "expected FirDeclarationStatus getter rewrites in ${inputJar.name}, actually rewrote 0 classes"
    }
    require(deepCopyRemapperRewrittenClasses > 0) {
        "expected DeepCopySymbolRemapper rewrites in ${inputJar.name}, actually rewrote 0 classes"
    }
}

private fun isSignatureFile(name: String): Boolean =
    name.startsWith("META-INF/") &&
        (name.endsWith(".SF") || name.endsWith(".DSA") || name.endsWith(".RSA"))

private fun writeJarEntry(out: JarOutputStream, name: String, bytes: ByteArray, isDirectory: Boolean) {
    val newEntry = JarEntry(name).apply { time = DOS_EPOCH_MS }
    out.putNextEntry(newEntry)
    if (!isDirectory) {
        out.write(bytes)
    }
    out.closeEntry()
}

private sealed interface CpEntry {
    data class Utf8(var value: String) : CpEntry
    data class SingleIndex(val tag: Int, var index: Int) : CpEntry
    data class PairIndex(val tag: Int, var index1: Int, var index2: Int) : CpEntry
    data class Raw(val tag: Int, val bytes: ByteArray, val wide: Boolean = false) : CpEntry
}

private class ParsedClass(
    val minor: Int,
    val major: Int,
    val cp: MutableList<CpEntry?>, // 1-indexed; slot 0 and wide trailing slots are null
    val tail: ByteArray,
)

private fun parseClass(bytes: ByteArray): ParsedClass {
    val dis = DataInputStream(ByteArrayInputStream(bytes))
    val magic = dis.readInt()
    require(magic == 0xCAFEBABE.toInt()) { "invalid class file magic: 0x${magic.toUInt().toString(16)}" }
    val minor = dis.readUnsignedShort()
    val major = dis.readUnsignedShort()
    val cpCount = dis.readUnsignedShort()
    val cp = MutableList<CpEntry?>(cpCount) { null }
    var i = 1
    while (i < cpCount) {
        when (val tag = dis.readUnsignedByte()) {
            1 -> cp[i] = CpEntry.Utf8(dis.readUTF())
            7, 8, 16, 19, 20 -> cp[i] = CpEntry.SingleIndex(tag, dis.readUnsignedShort())
            9, 10, 11, 12, 17, 18 -> cp[i] = CpEntry.PairIndex(tag, dis.readUnsignedShort(), dis.readUnsignedShort())
            3, 4 -> cp[i] = CpEntry.Raw(tag, ByteArray(4).also(dis::readFully))
            5, 6 -> {
                cp[i] = CpEntry.Raw(tag, ByteArray(8).also(dis::readFully), wide = true)
                i++
            }
            15 -> cp[i] = CpEntry.Raw(tag, ByteArray(3).also(dis::readFully))
            else -> error("unknown constant pool tag $tag at index $i")
        }
        i++
    }
    val tail = dis.readBytes()
    return ParsedClass(minor, major, cp, tail)
}

private fun serializeClass(parsed: ParsedClass, tail: ByteArray = parsed.tail): ByteArray {
    val baos = ByteArrayOutputStream(tail.size + parsed.cp.size * 16)
    val dos = DataOutputStream(baos)
    dos.writeInt(0xCAFEBABE.toInt())
    dos.writeShort(parsed.minor)
    dos.writeShort(parsed.major)
    dos.writeShort(parsed.cp.size)
    var i = 1
    while (i < parsed.cp.size) {
        when (val entry = parsed.cp[i]!!) {
            is CpEntry.Utf8 -> {
                dos.writeByte(1)
                dos.writeUTF(entry.value)
            }
            is CpEntry.SingleIndex -> {
                dos.writeByte(entry.tag)
                dos.writeShort(entry.index)
            }
            is CpEntry.PairIndex -> {
                dos.writeByte(entry.tag)
                dos.writeShort(entry.index1)
                dos.writeShort(entry.index2)
            }
            is CpEntry.Raw -> {
                dos.writeByte(entry.tag)
                dos.write(entry.bytes)
                if (entry.wide) i++
            }
        }
        i++
    }
    dos.write(tail)
    dos.flush()
    return baos.toByteArray()
}

/** Replaces exact UTF-8 constant-pool entries according to [replacements]. */
fun rewriteConstantPoolUtf8(classBytes: ByteArray, replacements: Map<String, String>): ByteArray {
    val parsed = parseClass(classBytes)
    var changed = 0
    for (entry in parsed.cp) {
        if (entry is CpEntry.Utf8) {
            val replacement = replacements[entry.value]
            if (replacement != null) {
                entry.value = replacement
                changed++
            }
        }
    }
    require(changed > 0) { "no constant-pool UTF-8 entry matched ${replacements.keys}" }
    return serializeClass(parsed)
}

/** Replaces matching substrings inside UTF-8 constant-pool entries; returns [classBytes] unchanged if none match. */
fun rewriteConstantPoolUtf8SubstringsIfPresent(
    classBytes: ByteArray,
    replacements: List<Pair<String, String>>,
): ByteArray {
    val parsed = parseClass(classBytes)
    var changed = 0
    for (entry in parsed.cp) {
        if (entry is CpEntry.Utf8) {
            var value = entry.value
            for ((from, to) in replacements) {
                if (from in value) {
                    value = value.replace(from, to)
                }
            }
            if (value != entry.value) {
                entry.value = value
                changed++
            }
        }
    }
    return if (changed > 0) serializeClass(parsed) else classBytes
}

/**
 * Rewrites `FirClassLikeSymbol`/`FirCallableSymbol` `getRawStatus()` and `getResolvedStatus()`
 * Methodref descriptors to the narrowed return subinterfaces introduced in Kotlin 2.5.20-dev-7220.
 */
fun rewriteFirSymbolStatusReturnTypesIfPresent(classBytes: ByteArray): ByteArray {
    val parsed = parseClass(classBytes)
    fun utf8(index: Int): String = (parsed.cp[index] as CpEntry.Utf8).value
    val descCache = mutableMapOf<String, Int>()
    val ntCache = mutableMapOf<Pair<Int, String>, Int>()
    var changed = 0

    for (idx in 1 until parsed.cp.size) {
        val entry = parsed.cp[idx]
        if (entry is CpEntry.PairIndex && entry.tag == 10) {
            val cls = parsed.cp[entry.index1] as CpEntry.SingleIndex
            val nt = parsed.cp[entry.index2] as CpEntry.PairIndex
            val owner = utf8(cls.index)
            val name = utf8(nt.index1)
            val desc = utf8(nt.index2)
            val newDesc = when {
                owner in FIR_CLASS_LIKE_SYMBOL_OWNERS && name == "getRawStatus" && desc == OLD_RAW_STATUS_DESC ->
                    NEW_CLASS_RAW_STATUS_DESC
                owner in FIR_CLASS_LIKE_SYMBOL_OWNERS && name == "getResolvedStatus" && desc == OLD_RESOLVED_STATUS_DESC ->
                    NEW_CLASS_RESOLVED_STATUS_DESC
                owner in FIR_CALLABLE_SYMBOL_OWNERS && name == "getRawStatus" && desc == OLD_RAW_STATUS_DESC ->
                    NEW_CALLABLE_RAW_STATUS_DESC
                owner in FIR_CALLABLE_SYMBOL_OWNERS && name == "getResolvedStatus" && desc == OLD_RESOLVED_STATUS_DESC ->
                    NEW_CALLABLE_RESOLVED_STATUS_DESC
                else -> null
            }
            if (newDesc != null) {
                val newNtIdx = ntCache.getOrPut(nt.index1 to newDesc) {
                    val descIdx = descCache.getOrPut(newDesc) {
                        val i = parsed.cp.size
                        parsed.cp.add(CpEntry.Utf8(newDesc))
                        i
                    }
                    val i = parsed.cp.size
                    parsed.cp.add(CpEntry.PairIndex(12, nt.index1, descIdx))
                    i
                }
                entry.index2 = newNtIdx
                changed++
            }
        }
    }
    return if (changed > 0) serializeClass(parsed) else classBytes
}

/** Replaces matching substrings inside UTF-8 constant-pool entries, requiring at least one match. */
fun rewriteConstantPoolUtf8Substrings(
    classBytes: ByteArray,
    replacements: List<Pair<String, String>>,
): ByteArray {
    val updated = rewriteConstantPoolUtf8SubstringsIfPresent(classBytes, replacements)
    require(updated !== classBytes) { "no constant-pool UTF-8 entry matched ${replacements.map { it.first }}" }
    return updated
}

/**
 * Rewrites `k250_dev_6460/CompatContextImpl.class` so `FirNamedFunction.getStatus()`,
 * `FirNamedFunctionBuilder.setStatus/getStatus()`, and `FirDeclarationStatusImpl` use the
 * `FirCallableDeclarationStatus` / `FirCallableDeclarationStatusImpl` types introduced in 2.5.20-dev-7220.
 */
fun rewriteK250CompatContext6460(classBytes: ByteArray): ByteArray {
    val parsed = parseClass(classBytes)
    fun utf8(index: Int): String = (parsed.cp[index] as CpEntry.Utf8).value
    val descCache = mutableMapOf<String, Int>()
    val ntCache = mutableMapOf<Pair<Int, String>, Int>()
    var methodChanged = 0

    for (idx in 1 until parsed.cp.size) {
        val entry = parsed.cp[idx]
        if (entry is CpEntry.PairIndex && entry.tag == 10) {
            val cls = parsed.cp[entry.index1] as CpEntry.SingleIndex
            val nt = parsed.cp[entry.index2] as CpEntry.PairIndex
            val owner = utf8(cls.index)
            val name = utf8(nt.index1)
            val desc = utf8(nt.index2)
            val newDesc = when {
                (owner == "org/jetbrains/kotlin/fir/declarations/FirNamedFunction" ||
                    owner == "org/jetbrains/kotlin/fir/declarations/builder/FirNamedFunctionBuilder") &&
                    name == "getStatus" && desc == OLD_RAW_STATUS_DESC ->
                    NEW_CALLABLE_RAW_STATUS_DESC
                owner == "org/jetbrains/kotlin/fir/declarations/builder/FirNamedFunctionBuilder" &&
                    name == "setStatus" && desc == "(L$STATUS_OWNER;)V" ->
                    "(Lorg/jetbrains/kotlin/fir/declarations/FirCallableDeclarationStatus;)V"
                else -> null
            }
            if (newDesc != null) {
                val newNtIdx = ntCache.getOrPut(nt.index1 to newDesc) {
                    val descIdx = descCache.getOrPut(newDesc) {
                        val i = parsed.cp.size
                        parsed.cp.add(CpEntry.Utf8(newDesc))
                        i
                    }
                    val i = parsed.cp.size
                    parsed.cp.add(CpEntry.PairIndex(12, nt.index1, descIdx))
                    i
                }
                entry.index2 = newNtIdx
                methodChanged++
            }
        }
    }
    require(methodChanged >= 3) { "expected >=3 status method rewrites in k250_dev_6460/CompatContextImpl, got $methodChanged" }
    val afterMethods = serializeClass(parsed)
    return rewriteConstantPoolUtf8Substrings(
        afterMethods,
        listOf(
            "org/jetbrains/kotlin/fir/declarations/impl/FirDeclarationStatusImpl" to
                "org/jetbrains/kotlin/fir/declarations/impl/FirCallableDeclarationStatusImpl",
        ),
    )
}

/**
 * Redirects `org/jetbrains/kotlin/fir/UtilsKt.copy$default` in `k250_dev_10106/CompatContextImpl.class`
 * to [FirDeclarationStatusShim].
 */
fun rewriteK250CompatContext10106(classBytes: ByteArray): ByteArray {
    val parsed = parseClass(classBytes)
    fun utf8(index: Int): String = (parsed.cp[index] as CpEntry.Utf8).value
    var changed = 0
    var shimClassIdx = -1

    for (idx in 1 until parsed.cp.size) {
        val entry = parsed.cp[idx]
        if (entry is CpEntry.PairIndex && entry.tag == 10) {
            val cls = parsed.cp[entry.index1] as CpEntry.SingleIndex
            val nt = parsed.cp[entry.index2] as CpEntry.PairIndex
            if (utf8(cls.index) == "org/jetbrains/kotlin/fir/UtilsKt" &&
                utf8(nt.index1) == "copy\$default" &&
                utf8(nt.index2) == OLD_UTILS_COPY_DEFAULT_DESC
            ) {
                if (shimClassIdx < 0) {
                    val utf8Idx = parsed.cp.size
                    parsed.cp.add(CpEntry.Utf8(STATUS_SHIM))
                    shimClassIdx = parsed.cp.size
                    parsed.cp.add(CpEntry.SingleIndex(7, utf8Idx))
                }
                entry.index1 = shimClassIdx
                changed++
            }
        }
    }
    require(changed == 1) { "expected 1 UtilsKt.copy\$default rewrite in k250_dev_10106/CompatContextImpl, got $changed" }
    return serializeClass(parsed)
}

/**
 * Rewrites `invokeinterface FirDeclarationStatus.<movedGetter>()Z` calls to
 * `invokestatic FirDeclarationStatusShim.<movedGetter>(FirDeclarationStatus)Z; nop; nop`.
 */
fun rewriteFirDeclarationStatusGettersIfPresent(classBytes: ByteArray): ByteArray {
    val parsed = parseClass(classBytes)
    fun utf8(index: Int): String = (parsed.cp[index] as CpEntry.Utf8).value
    val targetIndices = mutableSetOf<Int>()
    var shimClassIdx = -1
    var shimDescIdx = -1

    for (idx in 1 until parsed.cp.size) {
        val entry = parsed.cp[idx]
        if (entry is CpEntry.PairIndex && entry.tag == 11) {
            val cls = parsed.cp[entry.index1] as CpEntry.SingleIndex
            val nt = parsed.cp[entry.index2] as CpEntry.PairIndex
            val owner = utf8(cls.index)
            val name = utf8(nt.index1)
            val desc = utf8(nt.index2)
            if ((owner == STATUS_OWNER || owner == RESOLVED_STATUS_OWNER) &&
                name in MOVED_STATUS_GETTERS &&
                desc == "()Z"
            ) {
                if (shimClassIdx < 0) {
                    val utf8Idx = parsed.cp.size
                    parsed.cp.add(CpEntry.Utf8(STATUS_SHIM))
                    shimClassIdx = parsed.cp.size
                    parsed.cp.add(CpEntry.SingleIndex(7, utf8Idx))
                    shimDescIdx = parsed.cp.size
                    parsed.cp.add(CpEntry.Utf8(STATUS_SHIM_GETTER_DESC))
                }
                val newNtIdx = parsed.cp.size
                parsed.cp.add(CpEntry.PairIndex(12, nt.index1, shimDescIdx))
                parsed.cp[idx] = CpEntry.PairIndex(10, shimClassIdx, newNtIdx)
                targetIndices.add(idx)
            }
        }
    }
    if (targetIndices.isEmpty()) return classBytes
    val newTail = rewriteInvokeInterfaceToStaticInMethods(parsed, targetIndices)
    return serializeClass(parsed, newTail)
}

private fun rewriteInvokeInterfaceToStaticInMethods(parsed: ParsedClass, methodRefIndices: Set<Int>): ByteArray {
    val tail = parsed.tail.copyOf()
    val dis = DataInputStream(ByteArrayInputStream(tail))
    var pos = 0
    fun skipBytes(n: Int) {
        var remaining = n
        while (remaining > 0) {
            val skipped = dis.skipBytes(remaining)
            require(skipped > 0) { "unexpected EOF skipping $n bytes" }
            remaining -= skipped
        }
        pos += n
    }
    fun readU2(): Int {
        pos += 2
        return dis.readUnsignedShort()
    }
    fun readI4(): Int {
        pos += 4
        return dis.readInt()
    }
    skipBytes(6)
    val interfacesCount = readU2()
    skipBytes(interfacesCount * 2)
    val fieldsCount = readU2()
    repeat(fieldsCount) {
        skipBytes(6)
        val attrCount = readU2()
        repeat(attrCount) {
            skipBytes(2)
            skipBytes(readI4())
        }
    }
    val methodsCount = readU2()
    var patchedCalls = 0
    repeat(methodsCount) {
        skipBytes(6)
        val attrCount = readU2()
        repeat(attrCount) {
            val attrNameIdx = readU2()
            val attrLen = readI4()
            val attrName = (parsed.cp[attrNameIdx] as? CpEntry.Utf8)?.value
            if (attrName == "Code") {
                val attrStart = pos
                skipBytes(4) // max_stack, max_locals
                val codeLen = readI4()
                val codeStart = pos
                var offset = 0
                while (offset <= codeLen - 5) {
                    if ((tail[codeStart + offset].toInt() and 0xFF) == 0xB9 &&
                        (tail[codeStart + offset + 3].toInt() and 0xFF) == 0x01 &&
                        (tail[codeStart + offset + 4].toInt() and 0xFF) == 0x00
                    ) {
                        val ref = ((tail[codeStart + offset + 1].toInt() and 0xFF) shl 8) or
                            (tail[codeStart + offset + 2].toInt() and 0xFF)
                        if (ref in methodRefIndices) {
                            tail[codeStart + offset] = 0xB8.toByte() // invokestatic
                            tail[codeStart + offset + 3] = 0x00.toByte() // nop
                            tail[codeStart + offset + 4] = 0x00.toByte() // nop
                            patchedCalls++
                            offset += 5
                            continue
                        }
                    }
                    offset++
                }
                skipBytes(attrLen - (pos - attrStart))
            } else {
                skipBytes(attrLen)
            }
        }
    }
    require(patchedCalls >= methodRefIndices.size) {
        "expected >=${methodRefIndices.size} invokeinterface patches for $methodRefIndices, found $patchedCalls"
    }
    return tail
}

/**
 * Rewrites `FirTypeResolver.resolveType(7 args)` to `FirTypeResolverShim.resolveType(resolver, 7 args)`
 * to supply the 8th boolean parameter added in Kotlin 2.5.20-dev-7220.
 */
fun rewriteFirTypeResolverCall(classBytes: ByteArray): ByteArray {
    val parsed = parseClass(classBytes)
    fun utf8(index: Int): String = (parsed.cp[index] as CpEntry.Utf8).value

    var targetMethodRef = -1
    for (idx in 1 until parsed.cp.size) {
        val entry = parsed.cp[idx]
        if (entry is CpEntry.PairIndex && entry.tag == 10) {
            val cls = parsed.cp[entry.index1] as CpEntry.SingleIndex
            val nt = parsed.cp[entry.index2] as CpEntry.PairIndex
            if (utf8(cls.index) == TYPE_RESOLVER_OWNER &&
                utf8(nt.index1) == "resolveType" &&
                utf8(nt.index2) == OLD_RESOLVE_TYPE_DESC
            ) {
                val shimUtf8Idx = parsed.cp.size
                parsed.cp.add(CpEntry.Utf8(TYPE_RESOLVER_SHIM))
                val shimClassIdx = parsed.cp.size
                parsed.cp.add(CpEntry.SingleIndex(7, shimUtf8Idx))
                val newDescIdx = parsed.cp.size
                parsed.cp.add(CpEntry.Utf8(SHIM_RESOLVE_TYPE_DESC))
                val newNtIdx = parsed.cp.size
                parsed.cp.add(CpEntry.PairIndex(12, nt.index1, newDescIdx))
                entry.index1 = shimClassIdx
                entry.index2 = newNtIdx
                targetMethodRef = idx
                break
            }
        }
    }
    require(targetMethodRef > 0) { "no 7-arg FirTypeResolver.resolveType Methodref found" }

    val newTail = rewriteInvokeVirtualToStaticInMethods(parsed, targetMethodRef)
    return serializeClass(parsed, newTail)
}

/**
 * Rewrites `ConeTypeParameterType.getLookupTag().getTypeParameterSymbol()` in `FirTypeReader.class`
 * to call `ConeTypeParameterShim.getTypeParameterSymbol(type.getLookupTag())` against the new
 * `org.jetbrains.kotlin.fir.types.ConeTypeParameterLookupTag` package.
 */
fun rewriteFirTypeReader(classBytes: ByteArray): ByteArray {
    val parsed = parseClass(classBytes)
    fun utf8(index: Int): String = (parsed.cp[index] as CpEntry.Utf8).value

    var updatedReturnDesc = false
    for (entry in parsed.cp) {
        if (entry is CpEntry.Utf8 && entry.value == "()L$OLD_LOOKUP_TAG;") {
            entry.value = "()L$NEW_LOOKUP_TAG;"
            updatedReturnDesc = true
        }
    }
    require(updatedReturnDesc) { "FirTypeReader.class has no ()L$OLD_LOOKUP_TAG; descriptor" }

    var targetMethodRef = -1
    for (idx in 1 until parsed.cp.size) {
        val entry = parsed.cp[idx]
        if (entry is CpEntry.PairIndex && entry.tag == 10) {
            val cls = parsed.cp[entry.index1] as CpEntry.SingleIndex
            val nt = parsed.cp[entry.index2] as CpEntry.PairIndex
            if (utf8(cls.index) == OLD_LOOKUP_TAG &&
                utf8(nt.index1) == "getTypeParameterSymbol" &&
                utf8(nt.index2) == TYPE_PARAM_SYMBOL_DESC
            ) {
                (parsed.cp[cls.index] as CpEntry.Utf8).value = CONE_SHIM
                val newDescIdx = parsed.cp.size
                parsed.cp.add(CpEntry.Utf8(SHIM_TYPE_PARAM_SYMBOL_DESC))
                val newNtIdx = parsed.cp.size
                parsed.cp.add(CpEntry.PairIndex(12, nt.index1, newDescIdx))
                entry.index2 = newNtIdx
                targetMethodRef = idx
                break
            }
        }
    }
    require(targetMethodRef > 0) { "FirTypeReader.class has no ConeTypeParameterLookupTag.getTypeParameterSymbol Methodref" }

    val newTail = rewriteInvokeVirtualToStaticInMethods(parsed, targetMethodRef)
    return serializeClass(parsed, newTail)
}

private fun rewriteInvokeVirtualToStaticInMethods(parsed: ParsedClass, methodRefIndex: Int): ByteArray {
    val tail = parsed.tail.copyOf()
    val dis = DataInputStream(ByteArrayInputStream(tail))
    var pos = 0
    fun skipBytes(n: Int) {
        var remaining = n
        while (remaining > 0) {
            val skipped = dis.skipBytes(remaining)
            require(skipped > 0) { "unexpected EOF skipping $n bytes" }
            remaining -= skipped
        }
        pos += n
    }
    fun readU2(): Int {
        pos += 2
        return dis.readUnsignedShort()
    }
    fun readI4(): Int {
        pos += 4
        return dis.readInt()
    }
    // access_flags, this_class, super_class
    skipBytes(6)
    val interfacesCount = readU2()
    skipBytes(interfacesCount * 2)
    // fields
    val fieldsCount = readU2()
    repeat(fieldsCount) {
        skipBytes(6)
        val attrCount = readU2()
        repeat(attrCount) {
            skipBytes(2)
            skipBytes(readI4())
        }
    }
    // methods
    val methodsCount = readU2()
    var patchedCalls = 0
    val hi = (methodRefIndex ushr 8) and 0xFF
    val lo = methodRefIndex and 0xFF
    repeat(methodsCount) {
        skipBytes(6)
        val attrCount = readU2()
        repeat(attrCount) {
            val attrNameIdx = readU2()
            val attrLen = readI4()
            val attrName = (parsed.cp[attrNameIdx] as? CpEntry.Utf8)?.value
            if (attrName == "Code") {
                val attrStart = pos
                skipBytes(4) // max_stack, max_locals
                val codeLen = readI4()
                val codeStart = pos
                for (offset in 0 until codeLen - 2) {
                    if ((tail[codeStart + offset].toInt() and 0xFF) == 0xB6 &&
                        (tail[codeStart + offset + 1].toInt() and 0xFF) == hi &&
                        (tail[codeStart + offset + 2].toInt() and 0xFF) == lo
                    ) {
                        tail[codeStart + offset] = 0xB8.toByte() // invokestatic
                        patchedCalls++
                    }
                }
                skipBytes(attrLen - (pos - attrStart))
            } else {
                skipBytes(attrLen)
            }
        }
    }
    require(patchedCalls == 1) { "expected 1 invokevirtual #$methodRefIndex in FirTypeReader, found $patchedCalls" }
    return tail
}
