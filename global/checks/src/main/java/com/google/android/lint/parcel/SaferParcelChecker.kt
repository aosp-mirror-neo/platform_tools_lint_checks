/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.google.android.lint.parcel

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Context
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.android.tools.lint.detector.api.UastLintUtils
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiSubstitutor
import com.intellij.psi.PsiType
import com.intellij.psi.PsiTypeParameter
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UClassLiteralExpression
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UQualifiedReferenceExpression

@Suppress("UnstableApiUsage")
class SaferParcelChecker : Detector(), SourceCodeScanner {
    override fun getApplicableMethodNames(): List<String> =
            (MIGRATORS.map { it.method.name } + SAFER_METHODS.map { it.name }).distinct()

    override fun visitMethodCall(context: JavaContext, node: UCallExpression, method: PsiMethod) {
        val signature = getSignature(method)
        if (SAFER_METHODS.any { it.signature == signature }) {
            checkUnsafeSaferApiUsage(context, node, method)
            return
        }

        if (!isAtLeastT(context)) return
        val migrator = MIGRATORS.firstOrNull { it.method.signature == signature } ?: return
        migrator.report(context, node, method)
    }

    private fun checkUnsafeSaferApiUsage(
        context: JavaContext,
        node: UCallExpression,
        method: PsiMethod
    ) {
        val classArg = node.valueArguments.lastOrNull() ?: return
        val classLiteral = getClassLiteral(classArg)
        if (classLiteral != null) {
            val typeText = classLiteral.type?.canonicalText
            if (typeText in UNSAFE_CLASSES) {
                val className = method.containingClass?.name ?: "Parcel"
                val methodName = node.methodName ?: "read"
                context.report(
                    ISSUE_UNSAFE_API_USAGE,
                    node,
                    context.getLocation(node),
                    "Unsafe use of `$typeText.class` in `$className.$methodName()`. " +
                            "Use a concrete subclass instead to ensure type safety."
                )
            }
        }
    }

    private fun getClassLiteral(element: UElement?): UClassLiteralExpression? {
        var current = element
        while (current != null) {
            if (current is UClassLiteralExpression) return current
            if (current is UQualifiedReferenceExpression) {
                current = current.receiver
            } else {
                break
            }
        }
        return null
    }

    private fun getSignature(method: PsiMethod): String {
        val name = UastLintUtils.getQualifiedName(method)
        val signature = method.getSignature(PsiSubstitutor.EMPTY)
        val parameters =
                signature.parameterTypes.joinToString(transform = PsiType::getCanonicalText)
        val types = signature.typeParameters.map(PsiTypeParameter::getName)
        val prefix = if (types.isEmpty()) "" else types.joinToString(", ", "<", ">") + " "
        return "$prefix$name($parameters)"
    }

    private fun isAtLeastT(context: Context): Boolean {
        val project = if (context.isGlobalAnalysis()) context.mainProject else context.project
        if (context.isGlobalAnalysis() || !project.isAndroidProject) return true
        return project.minSdkVersion.featureLevel >= 33
    }

    companion object {
        @JvmField
        val ISSUE_UNSAFE_API_USAGE: Issue = Issue.create(
                id = "UnsafeParcelApi",
                briefDescription = "Use of unsafe deserialization API",
                explanation = """
                    You are using a deprecated deserialization API that doesn't accept the expected class as
                    a parameter. This means that unexpected classes could be instantiated and
                    unexpected code executed.

                    Please migrate to the safer alternative that takes an extra Class<T> parameter.
                    """.trimIndent(),
                category = Category.SECURITY,
                priority = 8,
                severity = Severity.WARNING,
                enabledByDefault = false,

                implementation = Implementation(
                        SaferParcelChecker::class.java,
                        Scope.JAVA_FILE_SCOPE
                )
        )

        // Parcel
        private val PARCEL_METHOD_READ_SERIALIZABLE =
            Method("android.os.Parcel", "readSerializable", listOf())
        private val PARCEL_METHOD_READ_ARRAY_LIST =
            Method("android.os.Parcel", "readArrayList", listOf("java.lang.ClassLoader"))
        private val PARCEL_METHOD_READ_LIST =
            Method("android.os.Parcel", "readList", listOf("java.util.List", "java.lang.ClassLoader"))
        private val PARCEL_METHOD_READ_PARCELABLE =
            Method(listOf("T"), "android.os.Parcel", "readParcelable", listOf("java.lang.ClassLoader"))
        private val PARCEL_METHOD_READ_PARCELABLE_LIST =
            Method(listOf("T"), "android.os.Parcel", "readParcelableList", listOf("java.util.List<T>", "java.lang.ClassLoader"))
        private val PARCEL_METHOD_READ_SPARSE_ARRAY =
            Method(listOf("T"), "android.os.Parcel", "readSparseArray", listOf("java.lang.ClassLoader"))
        private val PARCEL_METHOD_READ_ARRAY =
            Method("android.os.Parcel", "readArray", listOf("java.lang.ClassLoader"))
        private val PARCEL_METHOD_READ_PARCELABLE_ARRAY =
            Method("android.os.Parcel", "readParcelableArray", listOf("java.lang.ClassLoader"))

        // Bundle
        private val BUNDLE_METHOD_GET_SERIALIZABLE =
            Method("android.os.Bundle", "getSerializable", listOf("java.lang.String"))
        private val BUNDLE_METHOD_GET_PARCELABLE =
            Method(listOf("T"), "android.os.Bundle", "getParcelable", listOf("java.lang.String"))
        private val BUNDLE_METHOD_GET_PARCELABLE_ARRAY_LIST =
            Method(listOf("T"), "android.os.Bundle", "getParcelableArrayList", listOf("java.lang.String"))
        private val BUNDLE_METHOD_GET_PARCELABLE_ARRAY =
            Method("android.os.Bundle", "getParcelableArray", listOf("java.lang.String"))
        private val BUNDLE_METHOD_GET_SPARSE_PARCELABLE_ARRAY =
            Method(listOf("T"), "android.os.Bundle", "getSparseParcelableArray", listOf("java.lang.String"))

        // Intent
        private val INTENT_METHOD_GET_SERIALIZABLE_EXTRA =
            Method("android.content.Intent", "getSerializableExtra", listOf("java.lang.String"))
        private val INTENT_METHOD_GET_PARCELABLE_EXTRA =
            Method(listOf("T"), "android.content.Intent", "getParcelableExtra", listOf("java.lang.String"))
        private val INTENT_METHOD_GET_PARCELABLE_ARRAY_EXTRA =
            Method("android.content.Intent", "getParcelableArrayExtra", listOf("java.lang.String"))
        private val INTENT_METHOD_GET_PARCELABLE_ARRAY_LIST_EXTRA =
            Method(listOf("T"), "android.content.Intent", "getParcelableArrayListExtra", listOf("java.lang.String"))

        // TODO(b/389025439): Write migrators for methods below
        private val PARCEL_METHOD_READ_PARCELABLE_CREATOR =
            Method("android.os.Parcel", "readParcelableCreator", listOf("java.lang.ClassLoader"))

        // Safer (typed) APIs introduced in Android T
        private val PARCEL_METHOD_READ_PARCELABLE_SAFER =
            Method(listOf("T"), "android.os.Parcel", "readParcelable", listOf("java.lang.ClassLoader", "java.lang.Class<T>"))
        private val PARCEL_METHOD_READ_SERIALIZABLE_SAFER =
            Method(listOf("T"), "android.os.Parcel", "readSerializable", listOf("java.lang.ClassLoader", "java.lang.Class<T>"))
        private val PARCEL_METHOD_READ_PARCELABLE_ARRAY_SAFER =
            Method(listOf("T"), "android.os.Parcel", "readParcelableArray", listOf("java.lang.ClassLoader", "java.lang.Class<T>"))
        private val PARCEL_METHOD_READ_PARCELABLE_LIST_SAFER =
            Method(listOf("T"), "android.os.Parcel", "readParcelableList", listOf("java.util.List<T>", "java.lang.ClassLoader", "java.lang.Class<T>"))
        private val PARCEL_METHOD_READ_SPARSE_ARRAY_SAFER =
            Method(listOf("T"), "android.os.Parcel", "readSparseArray", listOf("java.lang.ClassLoader", "java.lang.Class<T>"))

        private val BUNDLE_METHOD_GET_PARCELABLE_SAFER =
            Method(listOf("T"), "android.os.Bundle", "getParcelable", listOf("java.lang.String", "java.lang.Class<T>"))
        private val BUNDLE_METHOD_GET_SERIALIZABLE_SAFER =
            Method(listOf("T"), "android.os.Bundle", "getSerializable", listOf("java.lang.String", "java.lang.Class<T>"))
        private val BUNDLE_METHOD_GET_PARCELABLE_ARRAY_SAFER =
            Method(listOf("T"), "android.os.Bundle", "getParcelableArray", listOf("java.lang.String", "java.lang.Class<T>"))
        private val BUNDLE_METHOD_GET_PARCELABLE_ARRAY_LIST_SAFER =
            Method(listOf("T"), "android.os.Bundle", "getParcelableArrayList", listOf("java.lang.String", "java.lang.Class<? extends T>"))
        private val BUNDLE_METHOD_GET_SPARSE_PARCELABLE_ARRAY_SAFER =
            Method(listOf("T"), "android.os.Bundle", "getSparseParcelableArray", listOf("java.lang.String", "java.lang.Class<? extends T>"))

        private val INTENT_METHOD_GET_PARCELABLE_EXTRA_SAFER =
            Method(listOf("T"), "android.content.Intent", "getParcelableExtra", listOf("java.lang.String", "java.lang.Class<T>"))
        private val INTENT_METHOD_GET_SERIALIZABLE_EXTRA_SAFER =
            Method(listOf("T"), "android.content.Intent", "getSerializableExtra", listOf("java.lang.String", "java.lang.Class<T>"))
        private val INTENT_METHOD_GET_PARCELABLE_ARRAY_EXTRA_SAFER =
            Method(listOf("T"), "android.content.Intent", "getParcelableArrayExtra", listOf("java.lang.String", "java.lang.Class<T>"))
        private val INTENT_METHOD_GET_PARCELABLE_ARRAY_LIST_EXTRA_SAFER =
            Method(listOf("T"), "android.content.Intent", "getParcelableArrayListExtra", listOf("java.lang.String", "java.lang.Class<? extends T>"))

        private val SAFER_METHODS = listOf(
            PARCEL_METHOD_READ_PARCELABLE_SAFER,
            PARCEL_METHOD_READ_SERIALIZABLE_SAFER,
            PARCEL_METHOD_READ_PARCELABLE_ARRAY_SAFER,
            PARCEL_METHOD_READ_PARCELABLE_LIST_SAFER,
            PARCEL_METHOD_READ_SPARSE_ARRAY_SAFER,
            BUNDLE_METHOD_GET_PARCELABLE_SAFER,
            BUNDLE_METHOD_GET_SERIALIZABLE_SAFER,
            BUNDLE_METHOD_GET_PARCELABLE_ARRAY_SAFER,
            BUNDLE_METHOD_GET_PARCELABLE_ARRAY_LIST_SAFER,
            BUNDLE_METHOD_GET_SPARSE_PARCELABLE_ARRAY_SAFER,
            INTENT_METHOD_GET_PARCELABLE_EXTRA_SAFER,
            INTENT_METHOD_GET_SERIALIZABLE_EXTRA_SAFER,
            INTENT_METHOD_GET_PARCELABLE_ARRAY_EXTRA_SAFER,
            INTENT_METHOD_GET_PARCELABLE_ARRAY_LIST_EXTRA_SAFER
        )

        private val UNSAFE_CLASSES = setOf(
            "android.os.Parcelable",
            "java.io.Serializable",
            "java.lang.Object"
        )

        private val PARCELABLE_REJECTS = setOf(
            "android.os.Parcelable",
            "java.lang.Object"
        )

        private val SERIALIZABLE_REJECTS = setOf(
            "java.io.Serializable",
            "java.lang.Object"
        )

        private val MIGRATORS = listOf(
            ReturnMigrator(PARCEL_METHOD_READ_PARCELABLE, PARCELABLE_REJECTS),
            ContainerArgumentMigrator(PARCEL_METHOD_READ_LIST, 0, "java.util.List", UNSAFE_CLASSES),
            ContainerReturnMigrator(PARCEL_METHOD_READ_ARRAY_LIST, "java.util.Collection", UNSAFE_CLASSES),
            ContainerReturnMigrator(PARCEL_METHOD_READ_SPARSE_ARRAY, "android.util.SparseArray", UNSAFE_CLASSES),
            ContainerArgumentMigrator(PARCEL_METHOD_READ_PARCELABLE_LIST, 0, "java.util.List", PARCELABLE_REJECTS),
            ReturnMigratorWithClassLoader(PARCEL_METHOD_READ_SERIALIZABLE, SERIALIZABLE_REJECTS),
            ArrayReturnMigrator(PARCEL_METHOD_READ_ARRAY, UNSAFE_CLASSES),
            ArrayReturnMigrator(PARCEL_METHOD_READ_PARCELABLE_ARRAY, PARCELABLE_REJECTS),

            ReturnMigrator(BUNDLE_METHOD_GET_PARCELABLE, PARCELABLE_REJECTS),
            ContainerReturnMigrator(BUNDLE_METHOD_GET_PARCELABLE_ARRAY_LIST, "java.util.Collection", PARCELABLE_REJECTS),
            ArrayReturnMigrator(BUNDLE_METHOD_GET_PARCELABLE_ARRAY, PARCELABLE_REJECTS),
            ContainerReturnMigrator(BUNDLE_METHOD_GET_SPARSE_PARCELABLE_ARRAY, "android.util.SparseArray", UNSAFE_CLASSES),
            ReturnMigrator(BUNDLE_METHOD_GET_SERIALIZABLE, SERIALIZABLE_REJECTS),

            ReturnMigrator(INTENT_METHOD_GET_PARCELABLE_EXTRA, PARCELABLE_REJECTS),
            ContainerReturnMigrator(INTENT_METHOD_GET_PARCELABLE_ARRAY_LIST_EXTRA, "java.util.Collection", PARCELABLE_REJECTS),
            ArrayReturnMigrator(INTENT_METHOD_GET_PARCELABLE_ARRAY_EXTRA, PARCELABLE_REJECTS),
            ReturnMigrator(INTENT_METHOD_GET_SERIALIZABLE_EXTRA, SERIALIZABLE_REJECTS),
        )
    }
}
