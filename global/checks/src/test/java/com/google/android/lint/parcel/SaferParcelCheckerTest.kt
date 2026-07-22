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

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.checks.infrastructure.TestLintTask
import com.android.tools.lint.checks.infrastructure.TestMode
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

@Suppress("UnstableApiUsage")
class SaferParcelCheckerTest : LintDetectorTest() {
    override fun getDetector(): Detector = SaferParcelChecker()

    override fun getIssues(): List<Issue> = listOf(
        SaferParcelChecker.ISSUE_UNSAFE_API_USAGE
    )

    override fun lint(): TestLintTask =
        super.lint()
            .allowMissingSdk(true)
            // We don't do partial analysis in the platform
            .skipTestModes(TestMode.PARTIAL)

    /** Parcel Tests */

    fun testParcelDetectUnsafeReadSerializable() {
        lint()
            .files(
                java(
                    """
                        package test.pkg;
                        import android.os.Parcel;
                        import java.io.Serializable;

                        public class TestClass {
                            private TestClass(Parcel p) {
                                Serializable ans = p.readSerializable();
                            }
                        }
                        """
                ).indented(),
                *includes
            )
            .expectIdenticalTestModeOutput(false)
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe Parcel.readSerializable() \
                        API usage [UnsafeParcelApi]
                                Serializable ans = p.readSerializable();
                                                   ~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadSerializable() {
        lint()
            .files(
                java(
                    """
                        package test.pkg;
                        import android.os.Parcel;
                        import java.io.Serializable;

                        public class TestClass {
                            private TestClass(Parcel p) {
                                String ans = p.readSerializable(null, String.class);
                            }
                        }
                        """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadArrayList() {
        lint()
            .files(
                java(
                    """
                        package test.pkg;
                        import android.os.Parcel;

                        public class TestClass {
                            private TestClass(Parcel p) {
                                ArrayList ans = p.readArrayList(null);
                            }
                        }
                        """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:6: Warning: Unsafe Parcel.readArrayList() API \
                        usage [UnsafeParcelApi]
                                ArrayList ans = p.readArrayList(null);
                                                ~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadArrayList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        ArrayList<Intent> ans = p.readArrayList(null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;
                                import java.util.List;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        List<Intent> list = new ArrayList<Intent>();
                                        p.readList(list, null);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:9: Warning: Unsafe Parcel.readList() API usage \
                        [UnsafeParcelApi]
                                p.readList(list, null);
                                ~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;
                                import java.util.List;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        List<Intent> list = new ArrayList<Intent>();
                                        p.readList(list, null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadParcelable() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        Intent ans = p.readParcelable(null);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe Parcel.readParcelable() API \
                        usage [UnsafeParcelApi]
                                Intent ans = p.readParcelable(null);
                                             ~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadParcelable() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        Intent ans = p.readParcelable(null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadParcelableWithParcelableClass() {
        lint()
            .files(
                java(
                    """
                        package test.pkg;
                        import android.os.Parcel;
                        import android.os.Parcelable;

                        public class TestClass {
                            private TestClass(Parcel p) {
                                Parcelable ans = p.readParcelable(null, Parcelable.class);
                            }
                        }
                        """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe use of android.os.Parcelable.class in Parcel.readParcelable(). Use a concrete subclass instead to ensure type safety. [UnsafeParcelApi]
                                Parcelable ans = p.readParcelable(null, Parcelable.class);
                                                 ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDetectUnsafeReadSerializableWithSerializableClass() {
        lint()
            .files(
                java(
                    """
                        package test.pkg;
                        import android.os.Parcel;
                        import java.io.Serializable;

                        public class TestClass {
                            private TestClass(Parcel p) {
                                Serializable ans = p.readSerializable(null, Serializable.class);
                            }
                        }
                        """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe use of java.io.Serializable.class in Parcel.readSerializable(). Use a concrete subclass instead to ensure type safety. [UnsafeParcelApi]
                                Serializable ans = p.readSerializable(null, Serializable.class);
                                                   ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelMigrationSuppressedForGenericBaseTypeParcelable() {
        lint()
            .files(
                java(
                    """
                        package test.pkg;
                        import android.os.Parcel;
                        import android.os.Parcelable;

                        public class TestClass {
                            private TestClass(Parcel p) {
                                Parcelable ans = p.readParcelable(null);
                            }
                        }
                        """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe Parcel.readParcelable() API usage [UnsafeParcelApi]
                                Parcelable ans = p.readParcelable(null);
                                                 ~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
            .expectFixDiffs("")
    }

    fun testParcelDetectUnsafeReadParcelableList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;
                                import java.util.List;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        List<Intent> list = new ArrayList<Intent>();
                                        List<Intent> ans = p.readParcelableList(list, null);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:9: Warning: Unsafe Parcel.readParcelableList() \
                        API usage [UnsafeParcelApi]
                                List<Intent> ans = p.readParcelableList(list, null);
                                                   ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadParcelableList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;
                                import java.util.List;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        List<Intent> list = new ArrayList<Intent>();
                                        List<Intent> ans =
                                                p.readParcelableList(list, null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadSparseArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;
                                import android.util.SparseArray;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        SparseArray<Intent> ans = p.readSparseArray(null);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:8: Warning: Unsafe Parcel.readSparseArray() API\
                         usage [UnsafeParcelApi]
                                SparseArray<Intent> ans = p.readSparseArray(null);
                                                          ~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadSparseArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;
                                import android.util.SparseArray;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        SparseArray<Intent> ans =
                                                p.readSparseArray(null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        Intent[] ans = p.readArray(null);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe Parcel.readArray() API\
                         usage [UnsafeParcelApi]
                                Intent[] ans = p.readArray(null);
                                               ~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        Intent[] ans = p.readArray(null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testParcelDetectUnsafeReadParcelableArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        Intent[] ans = p.readParcelableArray(null);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe Parcel.readParcelableArray() API\
                         usage [UnsafeParcelApi]
                                Intent[] ans = p.readParcelableArray(null);
                                               ~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testParcelDoesNotDetectSafeReadParcelableArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcel;

                                public class TestClass {
                                    private TestClass(Parcel p) {
                                        Intent[] ans = p.readParcelableArray(null, Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    /** Bundle Tests */

    fun testBundleDetectUnsafeGetParcelable() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        Intent ans = b.getParcelable("key");
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                    src/test/pkg/TestClass.java:7: Warning: Unsafe Bundle.getParcelable() API usage [UnsafeParcelApi]
                            Intent ans = b.getParcelable("key");
                                         ~~~~~~~~~~~~~~~~~~~~~~
                    0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testBundleDoesNotDetectSafeGetParcelable() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        Intent ans = b.getParcelable("key", Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testBundleDetectUnsafeGetParcelableArrayList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        ArrayList<Intent> ans = b.getParcelableArrayList("key");
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                    src/test/pkg/TestClass.java:7: Warning: Unsafe Bundle.getParcelableArrayList() API usage [UnsafeParcelApi]
                            ArrayList<Intent> ans = b.getParcelableArrayList("key");
                                                    ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                    0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testBundleDoesNotDetectSafeGetParcelableArrayList() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        ArrayList<Intent> ans = b.getParcelableArrayList("key", Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testBundleDetectUnsafeGetParcelableArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        Intent[] ans = b.getParcelableArray("key");
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                    src/test/pkg/TestClass.java:7: Warning: Unsafe Bundle.getParcelableArray() API usage [UnsafeParcelApi]
                            Intent[] ans = b.getParcelableArray("key");
                                           ~~~~~~~~~~~~~~~~~~~~~~~~~~~
                    0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testBundleDoesNotDetectSafeGetParcelableArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        Intent[] ans = b.getParcelableArray("key", Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testBundleDetectUnsafeGetSparseParcelableArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        SparseArray<Intent> ans = b.getSparseParcelableArray("key");
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                    src/test/pkg/TestClass.java:7: Warning: Unsafe Bundle.getSparseParcelableArray() API usage [UnsafeParcelApi]
                            SparseArray<Intent> ans = b.getSparseParcelableArray("key");
                                                      ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                    0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testBundleDoesNotDetectSafeGetSparseParcelableArray() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Bundle;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        SparseArray<Intent> ans = b.getSparseParcelableArray("key", Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    /** Intent Tests */

    fun testIntentDetectUnsafeGetParcelableExtra() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;

                                public class TestClass {
                                    private TestClass(Intent i) {
                                        Intent ans = i.getParcelableExtra("name");
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                    src/test/pkg/TestClass.java:6: Warning: Unsafe Intent.getParcelableExtra() API usage [UnsafeParcelApi]
                            Intent ans = i.getParcelableExtra("name");
                                         ~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                    0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testIntentDoesNotDetectSafeGetParcelableExtra() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;

                                public class TestClass {
                                    private TestClass(Intent i) {
                                        Intent ans = i.getParcelableExtra("name", Intent.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .run()
            .expect("No warnings.")
    }

    fun testBundleDetectUnsafeGetSerializableWithSerializableClass() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.os.Bundle;
                                import java.io.Serializable;

                                public class TestClass {
                                    private TestClass(Bundle b) {
                                        Serializable ans = b.getSerializable("name", Serializable.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .expectIdenticalTestModeOutput(false)
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe use of java.io.Serializable.class \
                        in Bundle.getSerializable(). Use a concrete subclass instead to ensure type safety. \
                        [UnsafeParcelApi]
                                Serializable ans = b.getSerializable("name", Serializable.class);
                                                   ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testIntentDetectUnsafeGetParcelableExtraWithParcelableClass() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import android.os.Parcelable;

                                public class TestClass {
                                    private TestClass(Intent i) {
                                        Parcelable ans = i.getParcelableExtra("name", Parcelable.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .expectIdenticalTestModeOutput(false)
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe use of android.os.Parcelable.class \
                        in Intent.getParcelableExtra(). Use a concrete subclass instead to ensure type safety. \
                        [UnsafeParcelApi]
                                Parcelable ans = i.getParcelableExtra("name", Parcelable.class);
                                                 ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testIntentDetectUnsafeGetSerializableExtraWithSerializableClass() {
        lint()
            .files(
                java(
                    """
                                package test.pkg;
                                import android.content.Intent;
                                import java.io.Serializable;

                                public class TestClass {
                                    private TestClass(Intent i) {
                                        Serializable ans = i.getSerializableExtra("name", Serializable.class);
                                    }
                                }
                                """
                ).indented(),
                *includes
            )
            .expectIdenticalTestModeOutput(false)
            .run()
            .expect(
                """
                        src/test/pkg/TestClass.java:7: Warning: Unsafe use of java.io.Serializable.class \
                        in Intent.getSerializableExtra(). Use a concrete subclass instead to ensure type safety. \
                        [UnsafeParcelApi]
                                Serializable ans = i.getSerializableExtra("name", Serializable.class);
                                                   ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                        0 errors, 1 warning
                        """.addLineContinuation()
            )
    }

    fun testBundleDetectUnsafeGetParcelableKotlin() {
        lint()
            .files(
                kotlin(
                    """
                    package test.pkg
                    import android.os.Bundle
                    import android.os.Parcelable

                    class TestClass(b: Bundle) {
                        init {
                            val ans = b.getParcelable("name", Parcelable::class.java)
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .expectIdenticalTestModeOutput(false)
            .run()
            .expect(
                """
                src/test/pkg/TestClass.kt:7: Warning: Unsafe use of android.os.Parcelable.class \
                in Bundle.getParcelable(). Use a concrete subclass instead to ensure type safety. \
                [UnsafeParcelApi]
                        val ans = b.getParcelable("name", Parcelable::class.java)
                                  ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """.addLineContinuation()
            )
    }

    fun testBundleGetParcelableArraySaferUnsafe() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.os.Bundle;
                    import android.os.Parcelable;

                    public class TestClass {
                        private void test(Bundle b) {
                            Parcelable[] ans = b.getParcelableArray("key", Parcelable.class);
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:7: Warning: Unsafe use of android.os.Parcelable.class in Bundle.getParcelableArray(). Use a concrete subclass instead to ensure type safety. [UnsafeParcelApi]
                        Parcelable[] ans = b.getParcelableArray("key", Parcelable.class);
                                           ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """
            )
    }

    fun testIntentGetParcelableArrayListExtraSaferUnsafe() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.content.Intent;
                    import android.os.Parcelable;
                    import java.util.ArrayList;

                    public class TestClass {
                        private void test(Intent i) {
                            ArrayList<Parcelable> ans = i.getParcelableArrayListExtra("key", Parcelable.class);
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:8: Warning: Unsafe use of android.os.Parcelable.class in Intent.getParcelableArrayListExtra(). Use a concrete subclass instead to ensure type safety. [UnsafeParcelApi]
                        ArrayList<Parcelable> ans = i.getParcelableArrayListExtra("key", Parcelable.class);
                                                    ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """.trimIndent()
            )
    }

    fun testReadParcelableListUnsafeMigrationSuppressed() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.os.Parcel;
                    import android.os.Parcelable;
                    import java.util.List;

                    public class TestClass {
                        private void test(Parcel p, List<Parcelable> list, ClassLoader cl) {
                            p.readParcelableList(list, cl);
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:8: Warning: Unsafe Parcel.readParcelableList() API usage [UnsafeParcelApi]
                        p.readParcelableList(list, cl);
                        ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """
            )
            .expectFixDiffs("")
    }

    fun testReadParcelableListWithAnnotationsUnsafeMigrationSuppressed() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.os.Parcel;
                    import android.os.Parcelable;
                    import java.util.List;
                    import java.lang.annotation.Target;
                    import java.lang.annotation.ElementType;

                    public class TestClass {
                        private void test(Parcel p, List<@MyAnnotation Parcelable> list, ClassLoader cl) {
                            p.readParcelableList(list, cl);
                        }
                    }

                    @Target(ElementType.TYPE_USE)
                    @interface MyAnnotation {}
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:10: Warning: Unsafe Parcel.readParcelableList() API usage [UnsafeParcelApi]
                        p.readParcelableList(list, cl);
                        ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """
            )
            .expectFixDiffs("")
    }

    fun testReadArrayListUnsafeMigrationSuppressed() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.os.Parcel;
                    import android.os.Parcelable;
                    import java.util.ArrayList;

                    public class TestClass {
                        private void test(Parcel p) {
                            ArrayList<Parcelable> ans = p.readArrayList(null);
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:8: Warning: Unsafe Parcel.readArrayList() API usage [UnsafeParcelApi]
                        ArrayList<Parcelable> ans = p.readArrayList(null);
                                                    ~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """.trimIndent()
            )
            .expectFixDiffs("")
    }

    fun testBundleGetParcelableArrayUnsafeMigrationSuppressed() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.os.Bundle;
                    import android.os.Parcelable;

                    public class TestClass {
                        private void test(Bundle b) {
                            Parcelable[] ans = b.getParcelableArray("key");
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:7: Warning: Unsafe Bundle.getParcelableArray() API usage [UnsafeParcelApi]
                        Parcelable[] ans = b.getParcelableArray("key");
                                           ~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """.trimIndent()
            )
            .expectFixDiffs("")
    }

    fun testBundleGetSparseParcelableArrayUnsafeMigrationSuppressed() {
        lint()
            .files(
                java(
                    """
                    package test.pkg;
                    import android.os.Bundle;
                    import android.os.Parcelable;
                    import android.util.SparseArray;

                    public class TestClass {
                        private void test(Bundle b) {
                            SparseArray<Parcelable> ans = b.getSparseParcelableArray("key");
                        }
                    }
                    """
                ).indented(),
                *includes
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:8: Warning: Unsafe Bundle.getSparseParcelableArray() API usage [UnsafeParcelApi]
                        SparseArray<Parcelable> ans = b.getSparseParcelableArray("key");
                                                      ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                0 errors, 1 warning
                """.trimIndent()
            )
            .expectFixDiffs("")
    }


    /** Stubs for classes used for testing */


    private val includes =
        arrayOf(
            manifest().minSdk("33"),
            java(
                """
                        package android.os;
                        import java.util.ArrayList;
                        import java.util.List;
                        import java.util.Map;
                        import java.util.HashMap;

                        public final class Parcel {
                            // Deprecated
                            public Object[] readArray(ClassLoader loader) { return null; }
                            public ArrayList readArrayList(ClassLoader loader) { return null; }
                            public HashMap readHashMap(ClassLoader loader) { return null; }
                            public void readList(List outVal, ClassLoader loader) {}
                            public void readMap(Map outVal, ClassLoader loader) {}
                            public <T extends Parcelable> T readParcelable(ClassLoader loader) { return null; }
                            public Parcelable[] readParcelableArray(ClassLoader loader) { return null; }
                            public Parcelable.Creator<?> readParcelableCreator(ClassLoader loader) { return null; }
                            public <T extends Parcelable> List<T> readParcelableList(List<T> list, ClassLoader cl) { return null; }
                            public Serializable readSerializable() { return null; }
                            public <T> SparseArray<T> readSparseArray(ClassLoader loader) { return null; }

                            // Replacements
                            public <T> T[] readArray(ClassLoader loader, Class<T> clazz) { return null; }
                            public <T> ArrayList<T> readArrayList(ClassLoader loader, Class<? extends T> clazz) { return null; }
                            public <K, V> HashMap<K,V> readHashMap(ClassLoader loader, Class<? extends K> clazzKey, Class<? extends V> clazzValue) { return null; }
                            public <T> void readList(List<? super T> outVal, ClassLoader loader, Class<T> clazz) {}
                            public <K, V> void readMap(Map<? super K, ? super V> outVal, ClassLoader loader, Class<K> clazzKey, Class<V> clazzValue) {}
                            public <T> T readParcelable(ClassLoader loader, Class<T> clazz) { return null; }
                            public <T> T[] readParcelableArray(ClassLoader loader, Class<T> clazz) { return null; }
                            public <T> Parcelable.Creator<T> readParcelableCreator(ClassLoader loader, Class<T> clazz) { return null; }
                            public <T> List<T> readParcelableList(List<T> list, ClassLoader cl, Class<T> clazz) { return null; }
                            public <T> T readSerializable(ClassLoader loader, Class<T> clazz) { return null; }
                            public <T> SparseArray<T> readSparseArray(ClassLoader loader, Class<? extends T> clazz) { return null; }
                        }
                        """
            ).indented(),
            java(
                """
                        package android.os;
                        import java.util.ArrayList;
                        import java.util.List;
                        import java.util.Map;
                        import java.util.HashMap;

                        public final class Bundle {
                            // Deprecated
                            public <T extends Parcelable> T getParcelable(String key) { return  null; }
                            public <T extends Parcelable> ArrayList<T> getParcelableArrayList(String key) { return null; }
                            public Parcelable[] getParcelableArray(String key) { return null; }
                            public <T extends Parcelable> SparseArray<T> getSparseParcelableArray(String key) { return null; }

                            // Replacements
                            public <T> T getParcelable(String key, Class<T> clazz) { return  null; }
                            public <T> T getSerializable(String key, Class<T> clazz) { return  null; }
                            public <T> ArrayList<T> getParcelableArrayList(String key, Class<? extends T> clazz) { return null; }
                            public <T> T[] getParcelableArray(String key, Class<T> clazz) { return null; }
                            public <T> SparseArray<T> getSparseParcelableArray(String key, Class<? extends T> clazz) { return null; }

                        }
                        """
            ).indented(),
            java(
                """
                        package android.os;
                        public interface Parcelable {}
                        """
            ).indented(),
            java(
                """
                        package android.content;
                        import android.os.Parcelable;
                        import java.util.ArrayList;
                        public class Intent implements Parcelable, Cloneable {
                            // Deprecated
                            public <T extends Parcelable> T getParcelableExtra(String name) { return null; }
                            public java.io.Serializable getSerializableExtra(String name) { return null; }
                            public <T extends Parcelable> ArrayList<T> getParcelableArrayListExtra(String name) { return null; }
                            public <T extends Parcelable> T[] getParcelableArrayExtra(String name) { return null; }

                            // Replacements
                            public <T> T getParcelableExtra(String name, Class<T> clazz) { return null; }
                            public <T> T getSerializableExtra(String name, Class<T> clazz) { return null; }
                            public <T> ArrayList<T> getParcelableArrayListExtra(String name, Class<? extends T> clazz) { return null; }
                            public <T> T[] getParcelableArrayExtra(String name, Class<T> clazz) { return null; }

                        }
                        """
            ).indented(),
            java(
                """
                        package android.util;
                        public class SparseArray<E> implements Cloneable {}
                        """
            ).indented(),
        )

    // Substitutes "backslash + new line" with an empty string to imitate line continuation
    private fun String.addLineContinuation(): String = this.trimIndent().replace("\\\n", "")
}
