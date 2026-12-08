package org.jetbrains.kotlinconf.bazel.metrocompat.shims

import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KClass
import kotlin.reflect.KProperty
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.descriptors.Visibility
import org.jetbrains.kotlin.diagnostics.DiagnosticFactory0DelegateProvider
import org.jetbrains.kotlin.diagnostics.DiagnosticFactory1DelegateProvider
import org.jetbrains.kotlin.diagnostics.DiagnosticFactory2DelegateProvider
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory0
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory1
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory2
import org.jetbrains.kotlin.diagnostics.KtDiagnosticsContainer
import org.jetbrains.kotlin.diagnostics.PositioningStrategyKind
import org.jetbrains.kotlin.diagnostics.PositioningStrategyKinds
import org.jetbrains.kotlin.diagnostics.Severity
import org.jetbrains.kotlin.fir.copy
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclarationStatus
import org.jetbrains.kotlin.fir.declarations.FirClassLikeDeclarationStatus
import org.jetbrains.kotlin.fir.declarations.FirDeclarationStatus
import org.jetbrains.kotlin.fir.resolve.FirTypeResolutionResult
import org.jetbrains.kotlin.fir.resolve.FirTypeResolver
import org.jetbrains.kotlin.fir.resolve.SupertypeSupplier
import org.jetbrains.kotlin.fir.resolve.TypeResolutionConfiguration
import org.jetbrains.kotlin.fir.symbols.ConeTypeParameterLookupTagImpl
import org.jetbrains.kotlin.fir.symbols.impl.FirTypeParameterSymbol
import org.jetbrains.kotlin.fir.types.ConeTypeParameterLookupTag
import org.jetbrains.kotlin.fir.types.FirTypeRef
import org.jetbrains.kotlin.ir.util.DeepCopySymbolRemapper
import org.jetbrains.kotlin.resolve.ReturnValueStatus

@Suppress("PropertyName", "unused")
object SourceElementPositioningStrategiesShim {
    val ABSTRACT_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.ABSTRACT_MODIFIER
    val DECLARATION_RETURN_TYPE: PositioningStrategyKind get() = PositioningStrategyKinds.DECLARATION_RETURN_TYPE
    val DEFAULT: PositioningStrategyKind get() = PositioningStrategyKinds.DEFAULT
    val INLINE_FUN_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.INLINE_FUN_MODIFIER
    val INNER_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.INNER_MODIFIER
    val MODALITY_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.MODALITY_MODIFIER
    val NAME_IDENTIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.NAME_IDENTIFIER
    val OVERRIDE_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.OVERRIDE_MODIFIER
    val PARAMETER_VARARG_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.PARAMETER_VARARG_MODIFIER
    val TYPE_PARAMETERS_LIST: PositioningStrategyKind get() = PositioningStrategyKinds.TYPE_PARAMETERS_LIST
    val VAL_OR_VAR_NODE: PositioningStrategyKind get() = PositioningStrategyKinds.VAL_OR_VAR_NODE
    val VISIBILITY_MODIFIER: PositioningStrategyKind get() = PositioningStrategyKinds.VISIBILITY_MODIFIER
}

class DiagnosticFactory0Shim(
    private val severity: Severity,
    private val positioningStrategy: PositioningStrategyKind,
    @Suppress("UNUSED_PARAMETER") psiType: KClass<*>,
    private val container: KtDiagnosticsContainer,
) {
    operator fun provideDelegate(
        thisRef: Any?,
        prop: KProperty<*>,
    ): ReadOnlyProperty<Any?, KtDiagnosticFactory0> =
        DiagnosticFactory0DelegateProvider(severity, positioningStrategy, container)
            .provideDelegate(thisRef, prop)
}

class DiagnosticFactory1Shim<A>(
    private val severity: Severity,
    private val positioningStrategy: PositioningStrategyKind,
    @Suppress("UNUSED_PARAMETER") psiType: KClass<*>,
    private val container: KtDiagnosticsContainer,
) {
    operator fun provideDelegate(
        thisRef: Any?,
        prop: KProperty<*>,
    ): ReadOnlyProperty<Any?, KtDiagnosticFactory1<A>> =
        DiagnosticFactory1DelegateProvider<A>(severity, positioningStrategy, container)
            .provideDelegate(thisRef, prop)
}

class DiagnosticFactory2Shim<A, B>(
    private val severity: Severity,
    private val positioningStrategy: PositioningStrategyKind,
    @Suppress("UNUSED_PARAMETER") psiType: KClass<*>,
    private val container: KtDiagnosticsContainer,
) {
    operator fun provideDelegate(
        thisRef: Any?,
        prop: KProperty<*>,
    ): ReadOnlyProperty<Any?, KtDiagnosticFactory2<A, B>> =
        DiagnosticFactory2DelegateProvider<A, B>(severity, positioningStrategy, container)
            .provideDelegate(thisRef, prop)
}

object ConeTypeParameterShim {
    @JvmStatic
    fun getTypeParameterSymbol(tag: ConeTypeParameterLookupTag): FirTypeParameterSymbol =
        (tag as ConeTypeParameterLookupTagImpl).typeParameterSymbol
}

@Suppress("unused", "UNUSED_PARAMETER")
object FirDeclarationStatusShim {
    @JvmStatic
    fun isCompanion(status: FirDeclarationStatus): Boolean =
        (status as? FirClassLikeDeclarationStatus)?.isCompanion == true

    @JvmStatic
    fun isInner(status: FirDeclarationStatus): Boolean =
        (status as? FirClassLikeDeclarationStatus)?.isInner == true

    @JvmStatic
    fun isConst(status: FirDeclarationStatus): Boolean =
        (status as? FirCallableDeclarationStatus)?.isConst == true

    @JvmStatic
    fun isLateInit(status: FirDeclarationStatus): Boolean =
        (status as? FirCallableDeclarationStatus)?.isLateInit == true

    @JvmStatic
    fun isOperator(status: FirDeclarationStatus): Boolean =
        (status as? FirCallableDeclarationStatus)?.isOperator == true

    @JvmStatic
    fun isOverride(status: FirDeclarationStatus): Boolean =
        (status as? FirCallableDeclarationStatus)?.isOverride == true

    @JvmStatic
    fun isSuspend(status: FirDeclarationStatus): Boolean =
        (status as? FirCallableDeclarationStatus)?.isSuspend == true

    @JvmStatic
    fun isInline(status: FirDeclarationStatus): Boolean = when (status) {
        is FirClassLikeDeclarationStatus -> status.isInline
        is FirCallableDeclarationStatus -> status.isInline
        else -> false
    }

    @JvmStatic
    @JvmName("copy\$default")
    fun copyDefault(
        status: FirDeclarationStatus,
        visibility: Visibility?,
        modality: Modality?,
        isExpect: Boolean,
        isActual: Boolean,
        isOverride: Boolean,
        isOperator: Boolean,
        isInfix: Boolean,
        isInline: Boolean,
        isTailRec: Boolean,
        isExternal: Boolean,
        isConst: Boolean,
        isLateInit: Boolean,
        isInner: Boolean,
        isCompanion: Boolean,
        isData: Boolean,
        isSuspend: Boolean,
        isStatic: Boolean,
        isFromSealedClass: Boolean,
        isFromEnumClass: Boolean,
        isFun: Boolean,
        hasStableParameterNames: Boolean,
        isValue: Boolean,
        isRichError: Boolean,
        returnValueStatus: ReturnValueStatus?,
        mask: Int,
        marker: Any?,
    ): FirDeclarationStatus =
        (status as FirCallableDeclarationStatus).copy(isOverride = isOverride)
}

@Suppress("unused")
object FirTypeResolverShim {
    @JvmStatic
    fun resolveType(
        resolver: FirTypeResolver,
        typeRef: FirTypeRef,
        configuration: TypeResolutionConfiguration,
        areBareTypesAllowed: Boolean,
        isOperandOfIsOperator: Boolean,
        resolveDeprecations: Boolean,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean,
    ): FirTypeResolutionResult =
        resolver.resolveType(
            typeRef,
            configuration,
            areBareTypesAllowed,
            isOperandOfIsOperator,
            resolveDeprecations,
            supertypeSupplier,
            expandTypeAliases,
            expandTypeAliases,
        )
}

@Suppress("unused")
class DeepCopySymbolRemapperShim(
    @Suppress("UNUSED_PARAMETER") descriptorsRemapper: Any? = null,
) : DeepCopySymbolRemapper()
