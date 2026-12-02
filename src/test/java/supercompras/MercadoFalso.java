package supercompras;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

public class MercadoFalso implements Mercado {

    private String nome;
    private Map<String, BigDecimal> precos = new HashMap<>();
    private BigDecimal frete = BigDecimal.ZERO;
    private String protocolo = "PROT-001";

    private Throwable falhaNaCotacao;
    private Throwable falhaNoFrete;
    private Throwable falhaNaCompra;

    private boolean tentarMutarLoteNaCotacao = false;
    private boolean tentarMutarMapasNaCompra = false;
    private int chamadasComprar = 0;

    public MercadoFalso(String nome) {
        this.nome = nome;
    }

    public MercadoFalso comPreco(String sku, String valor) {
        this.precos.put(sku, new BigDecimal(valor));
        return this;
    }

    public MercadoFalso comPrecos(Map<String, BigDecimal> mapaPrecos) {
        this.precos = mapaPrecos;
        return this;
    }

    public MercadoFalso comFrete(String valor) {
        this.frete = valor == null ? null : new BigDecimal(valor);
        return this;
    }

    public MercadoFalso comProtocolo(String protocolo) {
        this.protocolo = protocolo;
        return this;
    }

    public MercadoFalso falhandoNaCotacao(Throwable erro) {
        this.falhaNaCotacao = erro;
        return this;
    }

    public MercadoFalso falhandoNoFrete(Throwable erro) {
        this.falhaNoFrete = erro;
        return this;
    }

    public MercadoFalso falhandoNaCompra(Throwable erro) {
        this.falhaNaCompra = erro;
        return this;
    }

    public MercadoFalso tentandoMutarLoteNaCotacao() {
        this.tentarMutarLoteNaCotacao = true;
        return this;
    }

    public MercadoFalso tentandoMutarMapasNaCompra() {
        this.tentarMutarMapasNaCompra = true;
        return this;
    }

    public Map<String, BigDecimal> getMapaInternoDePrecos() {
        return precos;
    }

    public int getChamadasComprar() {
        return chamadasComprar;
    }

    @Override
    public String nome() {
        return nome;
    }

    @Override
    public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
            throws MercadoIndisponivelException {
        lancarSeConfigurado(falhaNaCotacao);
        if (tentarMutarLoteNaCotacao) {
            itens.put("HCK-9999", 1);
        }
        return precos;
    }

    @Override
    public BigDecimal frete(Map<String, Integer> itens) throws MercadoIndisponivelException {
        lancarSeConfigurado(falhaNoFrete);
        return frete;
    }

    @Override
    public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios)
            throws MercadoIndisponivelException {
        chamadasComprar++;
        lancarSeConfigurado(falhaNaCompra);
        if (tentarMutarMapasNaCompra) {
            precosUnitarios.put("HCK-9999", BigDecimal.ONE);
        }
        return protocolo;
    }

    private void lancarSeConfigurado(Throwable erro) throws MercadoIndisponivelException {
        if (erro == null) return;
        if (erro instanceof MercadoIndisponivelException e) throw e;
        if (erro instanceof RuntimeException e) throw e;
        if (erro instanceof Error e) throw e;
        throw new RuntimeException(erro);
    }
}
