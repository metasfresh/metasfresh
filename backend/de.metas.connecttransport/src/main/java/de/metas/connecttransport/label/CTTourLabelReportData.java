package de.metas.connecttransport.label;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import java.util.List;

/**
 * The data of the tour label report: the labels to print, one page each. The report ({@code JasperReportsJSON}) reads the array {@code labels}.
 */
@Value
public class CTTourLabelReportData
{
	@NonNull @JsonProperty("labels") ImmutableList<CTTourLabelData> labels;

	public static String toJsonString(@NonNull final List<CTTourLabelData> labels)
	{
		try
		{
			return JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(new CTTourLabelReportData(ImmutableList.copyOf(labels)));
		}
		catch (final JsonProcessingException e)
		{
			throw new AdempiereException("Failed converting tour labels to JSON", e);
		}
	}
}
