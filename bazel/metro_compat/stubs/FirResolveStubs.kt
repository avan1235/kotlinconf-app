@file:Suppress("unused", "UNUSED_PARAMETER")

package org.jetbrains.kotlin.fir.resolve

import org.jetbrains.kotlin.fir.types.FirTypeRef

class TypeResolutionConfiguration

abstract class SupertypeSupplier

class FirTypeResolutionResult

abstract class FirTypeResolver {
    abstract fun resolveType(
        typeRef: FirTypeRef,
        configuration: TypeResolutionConfiguration,
        areBareTypesAllowed: Boolean,
        isOperandOfIsOperator: Boolean,
        resolveDeprecations: Boolean,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean,
        expandTypeAliasesInTypeArguments: Boolean,
    ): FirTypeResolutionResult
}
