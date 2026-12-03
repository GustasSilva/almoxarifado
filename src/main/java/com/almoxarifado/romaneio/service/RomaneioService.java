package com.almoxarifado.romaneio.service;

import com.almoxarifado.empresa.service.EmpresaService;
import com.almoxarifado.romaneio.dto.RomaneioItemRequest;
import com.almoxarifado.romaneio.dto.RomaneioRequest;
import com.almoxarifado.romaneio.dto.RomaneioResponse;
import com.almoxarifado.romaneio.entity.Romaneio;
import com.almoxarifado.romaneio.entity.RomaneioItem;
import com.almoxarifado.romaneio.repository.RomaneioRepository;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/** Documento interno de separação e entrega. Não tem valor fiscal e não movimenta estoque. */
@Service
@RequiredArgsConstructor
public class RomaneioService {

    private final RomaneioRepository romaneioRepository;
    private final ProdutoRepository produtoRepository;
    private final EmpresaService empresaService;
    private final PdfRomaneioService pdfService;

    @Transactional
    public RomaneioResponse emitir(RomaneioRequest request) {
        var emitente = empresaService.emitente();
        Romaneio romaneio = Romaneio.builder()
                .numero(proximoNumero())
                .tipo(request.tipo())
                .emitenteRazaoSocial(emitente.getRazaoSocial())
                .emitenteCnpj(Documento.formatar(emitente.getCnpj()))
                .emitenteEndereco(emitente.getEndereco() != null ? emitente.getEndereco().emUmaLinha() : "")
                .destinatarioNome(request.destinatarioNome())
                .destinatarioCnpjCpf(Texto.vazioParaNulo(request.destinatarioCnpjCpf()))
                .destinatarioEndereco(Texto.vazioParaNulo(request.destinatarioEndereco()))
                .dataEmissao(LocalDateTime.now())
                .observacao(Texto.vazioParaNulo(request.observacao()))
                .valorTotal(BigDecimal.ZERO)
                .build();

        BigDecimal total = BigDecimal.ZERO;
        for (RomaneioItemRequest itemReq : request.itens()) {
            RomaneioItem item = buildItem(romaneio, itemReq);
            romaneio.getItens().add(item);
            total = total.add(item.getValorTotal());
        }
        romaneio.setValorTotal(total);

        return RomaneioResponse.from(romaneioRepository.save(romaneio));
    }

    @Transactional(readOnly = true)
    public RomaneioResponse buscarPorId(Long id) {
        return RomaneioResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public Page<RomaneioResponse> listar(Pageable pageable) {
        return romaneioRepository.findAllByOrderByCriadoEmDesc(pageable)
                .map(RomaneioResponse::from);
    }

    @Transactional(readOnly = true)
    public byte[] gerarPdf(Long id) {
        return pdfService.gerar(buscarEntidade(id));
    }

    private RomaneioItem buildItem(Romaneio romaneio, RomaneioItemRequest req) {
        var item = RomaneioItem.builder()
                .romaneio(romaneio)
                .descricao(req.descricao())
                .quantidade(req.quantidade())
                .unidadeMedida(req.unidadeMedida())
                .precoUnitario(req.precoUnitario())
                .valorTotal(req.quantidade().multiply(req.precoUnitario()).setScale(2, RoundingMode.HALF_UP))
                .build();

        if (req.produtoId() != null) {
            var produto = produtoRepository.findById(req.produtoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Produto", req.produtoId()));
            item.setProduto(produto);
        }

        return item;
    }

    private String proximoNumero() {
        return String.format("%09d", romaneioRepository.nextNumero());
    }

    private Romaneio buscarEntidade(Long id) {
        return romaneioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Romaneio", id));
    }
}
