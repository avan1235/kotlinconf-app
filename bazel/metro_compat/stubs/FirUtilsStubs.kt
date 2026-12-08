@file:Suppress("unused", "UNUSED_PARAMETER")
@file:JvmName("UtilsKt")

package org.jetbrains.kotlin.fir

import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.descriptors.Visibility
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclarationStatus
import org.jetbrains.kotlin.resolve.ReturnValueStatus

fun FirCallableDeclarationStatus.copy(
    visibility: Visibility? = null,
    modality: Modality? = null,
    isExpect: Boolean = false,
    isActual: Boolean = false,
    isOverride: Boolean = false,
    isOperator: Boolean = false,
    isInfix: Boolean = false,
    isInline: Boolean = false,
    isTailRec: Boolean = false,
    isExternal: Boolean = false,
    isConst: Boolean = false,
    isLateInit: Boolean = false,
    isFromSealedClass: Boolean = false,
    isFromEnumClass: Boolean = false,
    isSuspend: Boolean = false,
    isStatic: Boolean = false,
    hasStableParameterNames: Boolean = false,
    returnValueStatus: ReturnValueStatus = error("compile-only stub"),
): FirCallableDeclarationStatus = error("compile-only stub")
