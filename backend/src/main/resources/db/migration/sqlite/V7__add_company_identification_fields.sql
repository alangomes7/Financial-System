ALTER TABLE companies
  ADD COLUMN cnpj VARCHAR(14) CHECK (cnpj IS NULL OR length(cnpj) = 14);

ALTER TABLE companies
  ADD COLUMN cpf VARCHAR(11) CHECK (cpf IS NULL OR length(cpf) = 11);

ALTER TABLE companies
  ADD COLUMN ctf_number VARCHAR(30) CHECK (ctf_number IS NULL OR length(trim(ctf_number)) > 0);

UPDATE companies
   SET cnpj = tax_identifier
 WHERE length(tax_identifier) = 14;

UPDATE companies
   SET cpf = tax_identifier
 WHERE length(tax_identifier) = 11;
