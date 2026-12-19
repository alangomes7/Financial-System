ALTER TABLE companies
  ADD COLUMN cnpj VARCHAR(14),
  ADD COLUMN cpf VARCHAR(11),
  ADD COLUMN ctf_number VARCHAR(30);

UPDATE companies
   SET cnpj = tax_identifier
 WHERE char_length(tax_identifier) = 14;

UPDATE companies
   SET cpf = tax_identifier
 WHERE char_length(tax_identifier) = 11;

ALTER TABLE companies
  ADD CONSTRAINT chk_companies_cnpj_length
    CHECK (cnpj IS NULL OR char_length(cnpj) = 14),
  ADD CONSTRAINT chk_companies_cpf_length
    CHECK (cpf IS NULL OR char_length(cpf) = 11),
  ADD CONSTRAINT chk_companies_ctf_number_not_blank
    CHECK (ctf_number IS NULL OR char_length(btrim(ctf_number)) > 0);
