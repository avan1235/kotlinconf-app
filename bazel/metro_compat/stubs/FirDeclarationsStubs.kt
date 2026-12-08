@file:Suppress("unused")

package org.jetbrains.kotlin.fir.declarations

interface FirDeclarationStatus

interface FirClassLikeDeclarationStatus : FirDeclarationStatus {
    val isCompanion: Boolean
    val isInner: Boolean
    val isInline: Boolean
}

interface FirCallableDeclarationStatus : FirDeclarationStatus {
    val isConst: Boolean
    val isLateInit: Boolean
    val isOperator: Boolean
    val isOverride: Boolean
    val isSuspend: Boolean
    val isInline: Boolean
}
