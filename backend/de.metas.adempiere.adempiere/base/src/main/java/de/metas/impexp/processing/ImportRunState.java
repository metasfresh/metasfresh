package de.metas.impexp.processing;

/**
 * Where an import run stands after one execution of {@link IImportProcess#run()}.
 */
public enum ImportRunState
{
	/** Not a chained run: everything was done in this one execution (or a start that scheduled nothing, e.g. validate-only). */
	SINGLE_PASS,
	/** One more work package of the run was scheduled. */
	CHAIN_CONTINUES,
	/** The run is complete; this was its last work package. */
	CHAIN_FINISHED,
	/** The run ended because of an error before all rows were processed; starting the import again continues it. */
	CHAIN_STOPPED,
}
