package de.metas.connecttransport;

import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.organization.OrgId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;

/** Names a tour as the Connect-Transport run tour of a tour type, as the run-tour system configuration does on an instance. */
@UtilityClass
public class CTRunTourTestHelper
{
	public static void configureRunTour(@NonNull final CTTourType tourType, @NonNull final I_M_Tour tour)
	{
		Services.get(ISysConfigBL.class).setValue(CTTourInstanceRepository.getRunTourSysConfigName(tourType), tour.getM_Tour_ID(), ClientId.SYSTEM, OrgId.ANY);
	}
}
