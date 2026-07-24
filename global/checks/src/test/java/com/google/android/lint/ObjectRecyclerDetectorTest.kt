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

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.checks.infrastructure.TestLintTask
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

@Suppress("UnstableApiUsage")
class ObjectRecyclerDetectorTest : LintDetectorTest() {

    override fun getDetector(): Detector = ObjectRecyclerDetector()

    override fun getIssues(): List<Issue> = listOf(
        ObjectRecyclerDetector.ISSUE_RECYCLE,
        ObjectRecyclerDetector.ISSUE_UNSAFE_RECYCLE
    )

    override fun lint(): TestLintTask = super.lint().allowMissingSdk(true)

    private val parcelStub = java(
        """
        package android.os;

        public class Parcel {
            public static Parcel obtain() {
                return new Parcel();
            }
            public void recycle() {}
            public void writeInt(int val) {}
            public void unmarshall(byte[] data, int offset, int length) {}
            public void setDataPosition(int pos) {}
            public byte[] marshall() { return new byte[0]; }
        }
        """
    ).indented()

    private val typedArrayStub = java(
        """
        package android.content.res;

        public class TypedArray {
            public void recycle() {}
            public int getInt(int index, int defValue) { return defValue; }
        }
        """
    ).indented()

    private val motionEventStub = java(
        """
        package android.view;

        public class MotionEvent {
            public static MotionEvent obtain() { return new MotionEvent(); }
            public static MotionEvent obtain(MotionEvent o) { return new MotionEvent(); }
            public static MotionEvent obtainNoHistory(MotionEvent o) { return new MotionEvent(); }
            public void recycle() {}
        }
        """
    ).indented()

    private val velocityTrackerStub = java(
        """
        package android.view;

        public class VelocityTracker {
            public static VelocityTracker obtain() { return new VelocityTracker(); }
            public void recycle() {}
        }
        """
    ).indented()

    private val contextStub = java(
        """
        package android.content;

        import android.content.res.TypedArray;

        public class Context {
            public TypedArray obtainStyledAttributes(int[] attrs) {
                return new TypedArray();
            }
        }
        """
    ).indented()

    fun testParcelRecycledCorrectly() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public void testMethod() {
                            Parcel p = Parcel.obtain();
                            try {
                                p.writeInt(42);
                            } finally {
                                p.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testParcelNotRecycled() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public void testMethod() {
                            Parcel p = Parcel.obtain();
                            p.writeInt(42);
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:7: Error: The object of type android.os.Parcel is obtained but never recycled. Call recycle() in a finally block. [RecycleLeaks]
                        Parcel p = Parcel.obtain();
                        ~~~~~~~~~~~~~~~~~~~~~~~~~~~
                1 errors, 0 warnings
                """
            )
    }

    fun testParcelUnsafeRecycle() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public void testMethod() {
                            try {
                                Parcel p = Parcel.obtain();
                                p.writeInt(42);
                                p.recycle();
                            } catch (Exception e) {
                                // ignore
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:10: Error: Unsafe call to recycle(). It is called inside a try or catch block. Move it to a finally block to ensure it is always executed. [UnsafeRecycle]
                            p.recycle();
                            ~~~~~~~~~~~
                1 errors, 0 warnings
                """
            )
    }

    fun testTypedArrayRecycledCorrectly() {
        lint()
            .files(
                typedArrayStub,
                contextStub,
                java(
                    """
                    package test.pkg;

                    import android.content.Context;
                    import android.content.res.TypedArray;

                    public class TestClass {
                        public void testMethod(Context context) {
                            TypedArray a = context.obtainStyledAttributes(new int[0]);
                            try {
                                int x = a.getInt(0, 0);
                            } finally {
                                a.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testTypedArrayNotRecycled() {
        lint()
            .files(
                typedArrayStub,
                contextStub,
                java(
                    """
                    package test.pkg;

                    import android.content.Context;
                    import android.content.res.TypedArray;

                    public class TestClass {
                        public void testMethod(Context context) {
                            TypedArray a = context.obtainStyledAttributes(new int[0]);
                            int x = a.getInt(0, 0);
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:8: Error: The object of type android.content.res.TypedArray is obtained but never recycled. Call recycle() in a finally block. [RecycleLeaks]
                        TypedArray a = context.obtainStyledAttributes(new int[0]);
                        ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
                1 errors, 0 warnings
                """
            )
    }

    fun testInlineParcelObtainLeaks() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public void testMethod() {
                            process(Parcel.obtain());
                        }
                        private void process(Parcel p) {
                            p.recycle();
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.java:7: Error: Inline allocation of a recyclable object. It is not stored in a variable, so it cannot be recycled. [RecycleLeaks]
                        process(Parcel.obtain());
                                ~~~~~~~~~~~~~~~
                1 errors, 0 warnings
                """
            )
    }

    fun testParcelReturned() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public Parcel testMethod() {
                            Parcel p = Parcel.obtain();
                            p.writeInt(42);
                            return p;
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testParcelAssignedToField() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        private Parcel myParcel;
                        public void testMethod() {
                            Parcel p = Parcel.obtain();
                            p.writeInt(42);
                            myParcel = p;
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testParcelAssignedToFieldQualified() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        private Parcel myParcel;
                        public void testMethod() {
                            Parcel p = Parcel.obtain();
                            p.writeInt(42);
                            this.myParcel = p;
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testParcelAliasRecycled() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public void testMethod() {
                            Parcel p = Parcel.obtain();
                            Parcel alias = p;
                            try {
                                alias.writeInt(42);
                            } finally {
                                alias.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testKotlinParcelNotRecycled() {
        lint()
            .files(
                parcelStub,
                kotlin(
                    """
                    package test.pkg

                    import android.os.Parcel

                    class TestClass {
                        fun testMethod() {
                            val p = Parcel.obtain()
                            p.writeInt(42)
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expect(
                """
                src/test/pkg/TestClass.kt:7: Error: The object of type android.os.Parcel is obtained but never recycled. Call recycle() in a finally block. [RecycleLeaks]
                        val p = Parcel.obtain()
                        ~~~~~~~~~~~~~~~~~~~~~~~
                1 errors, 0 warnings
                """
            )
    }

    fun testKotlinParcelRecycledCorrectly() {
        lint()
            .files(
                parcelStub,
                kotlin(
                    """
                    package test.pkg

                    import android.os.Parcel

                    class TestClass {
                        fun testMethod() {
                            val p = Parcel.obtain()
                            try {
                                p.writeInt(42)
                            } finally {
                                p.recycle()
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testMotionEventObtainNoHistory() {
        lint()
            .files(
                java(
                    """
                    package android.view;

                    public class MotionEvent {
                        public static MotionEvent obtain() { return new MotionEvent(); }
                        public static MotionEvent obtainNoHistory(MotionEvent o) { return new MotionEvent(); }
                        public void recycle() {}
                    }
                    """
                ).indented(),
                java(
                    """
                    package test.pkg;

                    import android.view.MotionEvent;

                    public class TestClass {
                        public void testMethod(MotionEvent event) {
                            MotionEvent e = MotionEvent.obtainNoHistory(event);
                            try {
                                // use e
                            } finally {
                                e.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }
    fun testMotionEventObtain() {
        lint()
            .files(
                motionEventStub,
                java(
                    """
                    package test.pkg;

                    import android.view.MotionEvent;

                    public class TestClass {
                        public void testMethod() {
                            MotionEvent e = MotionEvent.obtain();
                            try {
                                // use e
                            } finally {
                                e.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testVelocityTrackerObtain() {
        lint()
            .files(
                velocityTrackerStub,
                java(
                    """
                    package test.pkg;

                    import android.view.VelocityTracker;

                    public class TestClass {
                        public void testMethod() {
                            VelocityTracker vt = VelocityTracker.obtain();
                            try {
                                // use vt
                            } finally {
                                vt.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testParcelAliasLateAssignmentRecycled() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public void testMethod() {
                            Parcel p = Parcel.obtain();
                            Parcel alias;
                            alias = p;
                            try {
                                alias.writeInt(42);
                            } finally {
                                alias.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testMotionEventObtainSubclass() {
        lint()
            .files(
                java(
                    """
                    package android.view;

                    public class MotionEvent {
                        public static MotionEvent obtain() { return new MotionEvent(); }
                        public void recycle() {}
                    }
                    """
                ).indented(),
                java(
                    """
                    package test.pkg;

                    import android.view.MotionEvent;

                    public class MyCustomEvent extends MotionEvent {
                        // Inherits obtain() and recycle()
                    }
                    """
                ).indented(),
                java(
                    """
                    package test.pkg;

                    public class TestClass {
                        public void testMethod() {
                            MyCustomEvent e = (MyCustomEvent) MyCustomEvent.obtain();
                            try {
                                // use e
                            } finally {
                                e.recycle();
                            }
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }

    fun testParcelArrayAssignment() {
        lint()
            .files(
                parcelStub,
                java(
                    """
                    package test.pkg;

                    import android.os.Parcel;

                    public class TestClass {
                        public Parcel[] testMethod() {
                            Parcel[] result = new Parcel[1];
                            Parcel p = Parcel.obtain();
                            result[0] = p;
                            return result;
                        }
                    }
                    """
                ).indented()
            )
            .run()
            .expectClean()
    }
}
