package de.metas.impexp;

/**
 * Explicit check that the database answers, used to tell "stop notification not sent because the database is gone"
 * from an ordinary notification failure (see {@link DataImportService}).
 */
@FunctionalInterface
public interface DatabaseReachabilityCheck
{
	/**
	 * @throws RuntimeException if the database cannot be reached
	 */
	void assertReachable();
}
