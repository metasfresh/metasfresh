-- The receive-as-issued co-product receipt reads the WeightNet snapshots of all issued HUs of an order at each issue
CREATE INDEX IF NOT EXISTS m_hu_attribute_snapshot_m_hu_id ON M_HU_Attribute_Snapshot (M_HU_ID)
;
