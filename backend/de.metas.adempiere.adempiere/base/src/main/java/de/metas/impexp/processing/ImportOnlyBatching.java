package de.metas.impexp.processing;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an {@link IImportProcess} class whose import can run as a chain of import-only batches
 * (it overrides {@link ImportProcessTemplate#getBatchGroupColumnNameOrNull()}, see {@link IImportProcess#isImportOnlyBatchingSupported()}).
 * <p>
 * It lets {@link IImportProcessFactory#isImportOnlyBatchingSupported(String)} answer from the registered class,
 * without creating a process just to ask it.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ImportOnlyBatching
{
}
