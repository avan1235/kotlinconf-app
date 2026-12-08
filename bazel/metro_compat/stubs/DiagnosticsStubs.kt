@file:Suppress("unused", "UNUSED_PARAMETER")

package org.jetbrains.kotlin.diagnostics

import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

enum class Severity

abstract class PositioningStrategyKind

abstract class PositioningStrategyKinds {
    object ABSTRACT_MODIFIER : PositioningStrategyKind()
    object DECLARATION_RETURN_TYPE : PositioningStrategyKind()
    object DEFAULT : PositioningStrategyKind()
    object INLINE_FUN_MODIFIER : PositioningStrategyKind()
    object INNER_MODIFIER : PositioningStrategyKind()
    object MODALITY_MODIFIER : PositioningStrategyKind()
    object NAME_IDENTIFIER : PositioningStrategyKind()
    object OVERRIDE_MODIFIER : PositioningStrategyKind()
    object PARAMETER_VARARG_MODIFIER : PositioningStrategyKind()
    object TYPE_PARAMETERS_LIST : PositioningStrategyKind()
    object VAL_OR_VAR_NODE : PositioningStrategyKind()
    object VISIBILITY_MODIFIER : PositioningStrategyKind()
}

abstract class KtDiagnosticsContainer

class KtDiagnosticFactory0

class KtDiagnosticFactory1<A>

class KtDiagnosticFactory2<A, B>

class DiagnosticFactory0DelegateProvider(
    severity: Severity,
    positioningStrategy: PositioningStrategyKind,
    container: KtDiagnosticsContainer,
) {
    fun provideDelegate(thisRef: Any?, prop: KProperty<*>): ReadOnlyProperty<Any?, KtDiagnosticFactory0> =
        error("compile-only stub")
}

class DiagnosticFactory1DelegateProvider<A>(
    severity: Severity,
    positioningStrategy: PositioningStrategyKind,
    container: KtDiagnosticsContainer,
) {
    fun provideDelegate(thisRef: Any?, prop: KProperty<*>): ReadOnlyProperty<Any?, KtDiagnosticFactory1<A>> =
        error("compile-only stub")
}

class DiagnosticFactory2DelegateProvider<A, B>(
    severity: Severity,
    positioningStrategy: PositioningStrategyKind,
    container: KtDiagnosticsContainer,
) {
    fun provideDelegate(thisRef: Any?, prop: KProperty<*>): ReadOnlyProperty<Any?, KtDiagnosticFactory2<A, B>> =
        error("compile-only stub")
}
