@file:Suppress("unused")

package org.jetbrains.kotlin.diagnostics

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
