/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Context
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Location
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.intellij.psi.PsiField
import com.intellij.psi.PsiLocalVariable
import com.intellij.psi.PsiType
import org.jetbrains.uast.UArrayAccessExpression
import org.jetbrains.uast.UBinaryExpression
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UDeclarationsExpression
import org.jetbrains.uast.UExpression
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UField
import org.jetbrains.uast.ULocalVariable
import org.jetbrains.uast.UQualifiedReferenceExpression
import org.jetbrains.uast.UReturnExpression
import org.jetbrains.uast.USimpleNameReferenceExpression
import org.jetbrains.uast.UTryExpression
import org.jetbrains.uast.UastBinaryOperator
import org.jetbrains.uast.getParentOfType
import org.jetbrains.uast.skipParenthesizedExprDown
import org.jetbrains.uast.toUElementOfType

@Suppress("UnstableApiUsage")
class ObjectRecyclerDetector : Detector(), SourceCodeScanner {

    // Thread-local map to ensure thread safety across concurrent file checks
    private val trackedVariables = ThreadLocal<MutableMap<PsiLocalVariable, TrackedVar>>()
    private val variableAliases = ThreadLocal<MutableMap<PsiLocalVariable, PsiLocalVariable>>()

    override fun getApplicableUastTypes(): List<Class<out UElement>> =
        listOf(
            ULocalVariable::class.java,
            UCallExpression::class.java,
            UReturnExpression::class.java,
            UBinaryExpression::class.java
        )

    override fun createUastHandler(context: JavaContext): UElementHandler =
        RecyclerUastHandler(context)

    override fun beforeCheckFile(context: Context) {
        trackedVariables.set(mutableMapOf())
        variableAliases.set(mutableMapOf())
    }

    override fun afterCheckFile(context: Context) {
        val map = trackedVariables.get() ?: return
        for (tracked in map.values) {
            if (!tracked.isRecycled && !tracked.escaped) {
                context.report(
                    ISSUE_RECYCLE,
                    tracked.location,
                    "The object of type `${tracked.typeFqn}` is obtained but never recycled. " +
                        "Call `recycle()` in a `finally` block."
                )
            }
        }
        trackedVariables.remove()
        variableAliases.remove()
    }

    private fun isTargetType(type: PsiType, context: JavaContext): Boolean {
        val psiClass = context.evaluator.getTypeClass(type) ?: return false
        for (targetType in TARGET_TYPES) {
            if (context.evaluator.inheritsFrom(psiClass, targetType, false)) {
                return true
            }
        }
        return false
    }

    private fun isAllocation(node: UCallExpression, context: JavaContext): Boolean {
        val methodName = node.methodName
        val resolved = node.resolve()
        val containingClass = resolved?.containingClass
        if (methodName == "obtain" || methodName == "obtainNoHistory") {
            val containingClassVal = containingClass ?: return false
            if (context.evaluator.inheritsFrom(containingClassVal, "android.os.Parcel", false) ||
                context.evaluator.inheritsFrom(containingClassVal, "android.view.VelocityTracker", false) ||
                context.evaluator.inheritsFrom(containingClassVal, "android.view.MotionEvent", false)
            ) {
                return true
            }
        }
        if (methodName == "obtainStyledAttributes" ||
            methodName == "obtainAttributes" ||
            methodName == "obtainTypedArray"
        ) {
            val containingClassVal = containingClass ?: return false
            if (context.evaluator.inheritsFrom(containingClassVal, "android.content.Context", false) ||
                context.evaluator.inheritsFrom(containingClassVal, "android.content.res.Resources", false)
            ) {
                return true
            }
        }
        return false
    }

    private inner class RecyclerUastHandler(val context: JavaContext) : UElementHandler() {

        private val localTracked: MutableMap<PsiLocalVariable, TrackedVar>
            get() = trackedVariables.get() ?: mutableMapOf()

        private val localAliases: MutableMap<PsiLocalVariable, PsiLocalVariable>
            get() = variableAliases.get() ?: mutableMapOf()

        private fun getCallExpression(element: UExpression?): UCallExpression? {
            var curr = element?.skipParenthesizedExprDown()
            if (curr is UQualifiedReferenceExpression) {
                curr = curr.selector.skipParenthesizedExprDown()
            }
            return curr as? UCallExpression
        }

        private fun getReferenceExpression(element: UExpression?): USimpleNameReferenceExpression? {
            var curr = element?.skipParenthesizedExprDown()
            if (curr is UQualifiedReferenceExpression) {
                curr = curr.selector.skipParenthesizedExprDown()
            }
            return curr as? USimpleNameReferenceExpression
        }

        private fun isResourceVariable(node: ULocalVariable): Boolean {
            val tryExpr = node.getParentOfType(UTryExpression::class.java) ?: return false
            return tryExpr.resourceVariables.any { it.javaPsi == node.javaPsi }
        }

        override fun visitLocalVariable(node: ULocalVariable) {
            val type = node.type ?: return
            if (isTargetType(type, context)) {
                if (isResourceVariable(node)) {
                    return
                }
                val call = getCallExpression(node.uastInitializer)
                if (call != null && isAllocation(call, context)) {
                    val psiVar = node.javaPsi as? PsiLocalVariable ?: return
                    val location = context.getLocation(node as UElement)
                    localTracked[psiVar] = TrackedVar(
                        name = node.name ?: "",
                        location = location,
                        typeFqn = type.canonicalText
                    )
                }
            }
        }

        override fun visitCallExpression(node: UCallExpression) {
            val methodName = node.methodName
            if (methodName == "recycle" || methodName == "close" || methodName == "use") {
                handleRecycleCall(node, methodName)
            } else {
                handleAllocationCall(node)
            }
        }

        override fun visitReturnExpression(node: UReturnExpression) {
            val returnVal = getReferenceExpression(node.returnExpression)
            if (returnVal != null) {
                val resolved = returnVal.resolve()
                if (resolved is PsiLocalVariable) {
                    val realVar = resolveRealVariable(resolved)
                    if (realVar != null) {
                        val tracked = localTracked[realVar]
                        if (tracked != null) {
                            tracked.escaped = true
                        }
                    }
                }
            }
        }

        override fun visitBinaryExpression(node: UBinaryExpression) {
            if (node.operator != UastBinaryOperator.ASSIGN) return
            val left = node.leftOperand.skipParenthesizedExprDown()
            val right = node.rightOperand.skipParenthesizedExprDown()
            val leftRef = getReferenceExpression(left)
            val rightRef = getReferenceExpression(right)

            handleAssignment(node, left, right, leftRef, rightRef)
        }

        private fun resolveRealVariable(
            psiVar: PsiLocalVariable,
            visited: MutableSet<PsiLocalVariable> = mutableSetOf()
        ): PsiLocalVariable? {
            if (!visited.add(psiVar)) {
                return null
            }
            if (localTracked.containsKey(psiVar)) {
                return psiVar
            }
            val alias = localAliases[psiVar]
            if (alias != null) {
                return resolveRealVariable(alias, visited)
            }
            val uVar = psiVar.toUElementOfType<ULocalVariable>() ?: return null
            val initializer = getReferenceExpression(uVar.uastInitializer)
            if (initializer != null) {
                val resolved = initializer.resolve()
                if (resolved is PsiLocalVariable) {
                    return resolveRealVariable(resolved, visited)
                }
            }
            return null
        }

        private fun isFieldOrEscaped(element: UExpression): Boolean {
            if (element is UArrayAccessExpression) {
                return true
            }
            val ref = getReferenceExpression(element)
            if (ref != null) {
                val resolved = ref.resolve()
                if (resolved is PsiField) {
                    return true
                }
            }
            return false
        }

        private fun isStoredOrReturned(node: UCallExpression): Boolean {
            var parent = node.uastParent
            while (parent != null) {
                if (parent is ULocalVariable ||
                    parent is UField ||
                    parent is UReturnExpression ||
                    (parent is UBinaryExpression && parent.operator == UastBinaryOperator.ASSIGN)
                ) {
                    return true
                }
                if (parent is UDeclarationsExpression) {
                    return false
                }
                parent = parent.uastParent
            }
            return false
        }

        private fun handleRecycleCall(node: UCallExpression, methodName: String) {
            val receiver = getReferenceExpression(node.receiver) ?: return
            val resolved = receiver.resolve() as? PsiLocalVariable ?: return
            val realVar = resolveRealVariable(resolved) ?: return
            val tracked = localTracked[realVar] ?: return

            tracked.isRecycled = true
            tracked.recycleCallLocation = context.getLocation(node)
            if (methodName != "use" && isInTryOrCatchBlock(node)) {
                context.report(
                    ISSUE_UNSAFE_RECYCLE,
                    context.getLocation(node),
                    "Unsafe call to `$methodName()`. It is called inside a `try` or `catch` block. " +
                        "Move it to a `finally` block to ensure it is always executed."
                )
            }
        }

        private fun handleAllocationCall(node: UCallExpression) {
            if (isAllocation(node, context)) {
                if (!isStoredOrReturned(node)) {
                    context.report(
                        ISSUE_RECYCLE,
                        context.getLocation(node),
                        "Inline allocation of a recyclable object. It is not stored in a variable, so it cannot be recycled."
                    )
                }
            }
            // Handle Method Call Escapes
            for (arg in node.valueArguments) {
                val ref = getReferenceExpression(arg) ?: continue
                val resolved = ref.resolve() as? PsiLocalVariable ?: continue
                val realVar = resolveRealVariable(resolved) ?: continue
                val tracked = localTracked[realVar] ?: continue
                tracked.escaped = true
            }
        }

        private fun handleAssignment(
            node: UBinaryExpression,
            left: UExpression,
            right: UExpression,
            leftRef: USimpleNameReferenceExpression?,
            rightRef: USimpleNameReferenceExpression?
        ) {
            if (rightRef != null) {
                val resolvedRight = rightRef.resolve() as? PsiLocalVariable ?: return
                val realVar = resolveRealVariable(resolvedRight)
                if (realVar != null) {
                    val tracked = localTracked[realVar]
                    if (tracked != null && isFieldOrEscaped(left)) {
                        tracked.escaped = true
                    }
                }
                // Record late assignment alias
                if (leftRef != null) {
                    val resolvedLeft = leftRef.resolve() as? PsiLocalVariable ?: return
                    if (isTargetType(resolvedLeft.type, context)) {
                        val realRight = resolveRealVariable(resolvedRight) ?: resolvedRight
                        localAliases[resolvedLeft] = realRight
                    }
                }
            } else {
                // Right is not a reference, if left is an alias, it is no longer one
                if (leftRef != null) {
                    val resolvedLeft = leftRef.resolve() as? PsiLocalVariable ?: return
                    localAliases.remove(resolvedLeft)
                }
            }

            // Track Assignments & Report Overwrites
            if (leftRef != null) {
                val resolvedLeft = leftRef.resolve() as? PsiLocalVariable ?: return
                val type = resolvedLeft.type ?: return
                if (isTargetType(type, context)) {
                    val rightCall = getCallExpression(right)
                    if (rightCall != null && isAllocation(rightCall, context)) {
                        val oldTracked = localTracked[resolvedLeft]
                        if (oldTracked != null && !oldTracked.isRecycled && !oldTracked.escaped) {
                            val startLine = oldTracked.location.start?.line
                            val lineMsg = if (startLine != null) " at line ${startLine + 1}" else ""
                            context.report(
                                ISSUE_RECYCLE,
                                context.getLocation(node as UElement),
                                "The object of type `${oldTracked.typeFqn}` is overwritten before being recycled. " +
                                    "It was obtained$lineMsg."
                            )
                        }
                        val location = context.getLocation(node as UElement)
                        localTracked[resolvedLeft] = TrackedVar(
                            name = resolvedLeft.name ?: "",
                            location = location,
                            typeFqn = type.canonicalText
                        )
                    }
                }
            }
        }
    }

    private fun isInTryOrCatchBlock(element: UElement): Boolean {
        var curr: UElement? = element
        while (curr != null) {
            val parent = curr.uastParent
            if (parent is UTryExpression) {
                if (parent.finallyClause == curr) {
                    return false
                }
                if (parent.tryClause == curr || parent.catchClauses.contains(curr)) {
                    return true
                }
            }
            curr = parent
        }
        return false
    }

    private data class TrackedVar(
        val name: String,
        val location: Location,
        val typeFqn: String,
        var isRecycled: Boolean = false,
        var recycleCallLocation: Location? = null,
        var escaped: Boolean = false
    )

    companion object {
        private val TARGET_TYPES = arrayOf(
            "android.content.res.TypedArray",
            "android.os.Parcel",
            "android.view.VelocityTracker",
            "android.view.MotionEvent"
        )

        @JvmField
        val ISSUE_RECYCLE: Issue = Issue.create(
            id = "RecycleLeaks",
            briefDescription = "Missing recycle() call",
            explanation = """
                Many classes in Android (like `TypedArray`, `Parcel`, `VelocityTracker`, `MotionEvent`) \
                use pools of objects. If you fail to call `recycle()`, these objects will leak and \
                cause garbage collection pressure.

                Always call `recycle()` when you are done with the object, preferably in a `finally` block.
            """,
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                ObjectRecyclerDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            ),
            enabledByDefault = false
        )

        @JvmField
        val ISSUE_UNSAFE_RECYCLE: Issue = Issue.create(
            id = "UnsafeRecycle",
            briefDescription = "Unsafe recycle() call",
            explanation = """
                Calling `recycle()` inside a `try` block or `catch` block is unsafe because \
                if an exception is thrown before the `recycle()` call is reached, the object \
                will leak.

                Always wrap the usage in a `try-finally` block and call `recycle()` in the `finally` block.
            """,
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                ObjectRecyclerDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            ),
            enabledByDefault = false
        )
    }
}
