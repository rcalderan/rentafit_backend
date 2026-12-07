-- V46__add_fiscal_document_payment_link.sql
-- Vincula documentos fiscais à parcela de locação que originou a emissão.
-- payment_id é volátil em revisões de contrato (parcelas são recriadas com
-- novos UUIDs); installment_number é a chave estável usada para re-vincular
-- o documento à nova parcela no confirm() da revisão.

ALTER TABLE fiscal_documents
    ADD COLUMN payment_id UUID,
    ADD COLUMN installment_number INTEGER;

CREATE INDEX idx_fiscal_documents_payment ON fiscal_documents(payment_id);

COMMENT ON COLUMN fiscal_documents.payment_id IS 'Parcela (rental_payments.id) que originou a emissão; null = nota do contrato inteiro';
COMMENT ON COLUMN fiscal_documents.installment_number IS 'Número da parcela (chave estável) usado para re-vincular após revisão de contrato';
