package de.metas.connecttransport.label.process;

import de.metas.connecttransport.label.CTTourLabelService;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessPreconditionsResolution;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/** Prints all tour labels of the selected Connect-Transport tour (back office), also those printed before, with their label IDs. */
public class CT_Tour_PrintTourLabels extends JavaProcess implements IProcessPrecondition
{
	@NonNull private final CTTourLabelService tourLabelService = SpringContextHolder.instance.getBean(CTTourLabelService.class);

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable(@NonNull final IProcessPreconditionsContext context)
	{
		if (context.isNoSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}
		if (!context.isSingleSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNotSingleSelection();
		}
		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		tourLabelService.printTour(CTTourId.ofRepoId(getRecord_ID()));
		return MSG_OK;
	}
}
