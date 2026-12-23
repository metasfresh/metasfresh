// Generated Model - DO NOT CHANGE
package de.metas.tourplanning.model;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for M_Tour_Instance
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_M_Tour_Instance extends org.compiere.model.PO implements I_M_Tour_Instance, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -1125516260L;

    /** Standard Constructor */
    public X_M_Tour_Instance (final Properties ctx, final int M_Tour_Instance_ID, @Nullable final String trxName)
    {
      super (ctx, M_Tour_Instance_ID, trxName);
    }

    /** Load Constructor */
    public X_M_Tour_Instance (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
    {
      super (ctx, rs, trxName);
    }


	/** Load Meta Data */
	@Override
	protected org.compiere.model.POInfo initPO(final Properties ctx)
	{
		return org.compiere.model.POInfo.getPOInfo(Table_Name);
	}

	@Override
	public void setCT_FinalSentAt (final @Nullable java.sql.Timestamp CT_FinalSentAt)
	{
		set_Value (COLUMNNAME_CT_FinalSentAt, CT_FinalSentAt);
	}

	@Override
	public java.sql.Timestamp getCT_FinalSentAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_FinalSentAt);
	}

	@Override
	public void setDeliveryDate (final java.sql.Timestamp DeliveryDate)
	{
		set_ValueNoCheck (COLUMNNAME_DeliveryDate, DeliveryDate);
	}

	@Override
	public java.sql.Timestamp getDeliveryDate() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_DeliveryDate);
	}

	@Override
	public void setM_ShipperTransportation_ID (final int M_ShipperTransportation_ID)
	{
		if (M_ShipperTransportation_ID < 1) 
			set_Value (COLUMNNAME_M_ShipperTransportation_ID, null);
		else 
			set_Value (COLUMNNAME_M_ShipperTransportation_ID, M_ShipperTransportation_ID);
	}

	@Override
	public int getM_ShipperTransportation_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_ShipperTransportation_ID);
	}

	@Override
	public de.metas.tourplanning.model.I_M_Tour getM_Tour()
	{
		return get_ValueAsPO(COLUMNNAME_M_Tour_ID, de.metas.tourplanning.model.I_M_Tour.class);
	}

	@Override
	public void setM_Tour(final de.metas.tourplanning.model.I_M_Tour M_Tour)
	{
		set_ValueFromPO(COLUMNNAME_M_Tour_ID, de.metas.tourplanning.model.I_M_Tour.class, M_Tour);
	}

	@Override
	public void setM_Tour_ID (final int M_Tour_ID)
	{
		if (M_Tour_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Tour_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Tour_ID, M_Tour_ID);
	}

	@Override
	public int getM_Tour_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Tour_ID);
	}

	@Override
	public void setM_Tour_Instance_ID (final int M_Tour_Instance_ID)
	{
		if (M_Tour_Instance_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Tour_Instance_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Tour_Instance_ID, M_Tour_Instance_ID);
	}

	@Override
	public int getM_Tour_Instance_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Tour_Instance_ID);
	}

	@Override
	public void setProcessed (final boolean Processed)
	{
		set_Value (COLUMNNAME_Processed, Processed);
	}

	@Override
	public boolean isProcessed() 
	{
		return get_ValueAsBoolean(COLUMNNAME_Processed);
	}

	@Override
	public void setQtyDelivered_LU (final BigDecimal QtyDelivered_LU)
	{
		set_Value (COLUMNNAME_QtyDelivered_LU, QtyDelivered_LU);
	}

	@Override
	public BigDecimal getQtyDelivered_LU() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_QtyDelivered_LU);
		return bd != null ? bd : BigDecimal.ZERO;
	}

	@Override
	public void setQtyDelivered_TU (final BigDecimal QtyDelivered_TU)
	{
		set_Value (COLUMNNAME_QtyDelivered_TU, QtyDelivered_TU);
	}

	@Override
	public BigDecimal getQtyDelivered_TU() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_QtyDelivered_TU);
		return bd != null ? bd : BigDecimal.ZERO;
	}

	@Override
	public void setQtyOrdered_LU (final BigDecimal QtyOrdered_LU)
	{
		set_Value (COLUMNNAME_QtyOrdered_LU, QtyOrdered_LU);
	}

	@Override
	public BigDecimal getQtyOrdered_LU() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_QtyOrdered_LU);
		return bd != null ? bd : BigDecimal.ZERO;
	}

	@Override
	public void setQtyOrdered_TU (final BigDecimal QtyOrdered_TU)
	{
		set_Value (COLUMNNAME_QtyOrdered_TU, QtyOrdered_TU);
	}

	@Override
	public BigDecimal getQtyOrdered_TU() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_QtyOrdered_TU);
		return bd != null ? bd : BigDecimal.ZERO;
	}

	@Override
	public void setQtyToDeliver_LU (final BigDecimal QtyToDeliver_LU)
	{
		set_Value (COLUMNNAME_QtyToDeliver_LU, QtyToDeliver_LU);
	}

	@Override
	public BigDecimal getQtyToDeliver_LU() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_QtyToDeliver_LU);
		return bd != null ? bd : BigDecimal.ZERO;
	}

	@Override
	public void setQtyToDeliver_TU (final BigDecimal QtyToDeliver_TU)
	{
		set_Value (COLUMNNAME_QtyToDeliver_TU, QtyToDeliver_TU);
	}

	@Override
	public BigDecimal getQtyToDeliver_TU() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_QtyToDeliver_TU);
		return bd != null ? bd : BigDecimal.ZERO;
	}
}