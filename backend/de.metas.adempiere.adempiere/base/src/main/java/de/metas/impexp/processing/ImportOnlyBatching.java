package de.metas.impexp.processing;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an {@link ImportProcessTemplate} class whose import can run as a chain of import-only batches (see {@link ImportProcessTemplate#isImportOnlyBatchingSupported()}).
 * <p>
 * This is the single source of truth: {@link ImportProcessTemplate#getBatchGroupColumnNameOrNull()} reads {@link #batchGroupColumnName()} from it,
 * and {@link IImportProcessFactory#isImportOnlyBatchingSupported(String)} answers from the registered class without creating a process.
 * {@link Inherited}, so a subclass of a batching process batches too.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ImportOnlyBatching
{
	/**
	 * The column that, together with {@code AD_Org_ID}, groups the rows of one target record (e.g. the product's value),
	 * so that the import-only batches never split such a group.
	 */
	String batchGroupColumnName();
}
