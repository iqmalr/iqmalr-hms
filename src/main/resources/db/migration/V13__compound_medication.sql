ALTER TABLE t_prescription_item
    ADD COLUMN compound_quantity integer CHECK (compound_quantity > 0),
    ADD COLUMN compound_form     varchar(10);
