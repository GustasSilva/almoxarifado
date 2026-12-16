export type Perfil = "ADMIN" | "OPERADOR" | "VISUALIZADOR";
export type TipoMovimentacao = "ENTRADA" | "SAIDA";
export type StatusRomaneio = "EMITIDA" | "CANCELADA";
export type StatusNotaEntrada = "PENDENTE" | "LANCADA";
export type MotivoMovimentacao =
  | "COMPRA" | "DEVOLUCAO_FORNECEDOR" | "DEVOLUCAO_CLIENTE"
  | "TRANSFERENCIA" | "USO_INTERNO" | "AJUSTE_INVENTARIO"
  | "PERDA" | "VENDA" | "ESTORNO_VENDA" | "OUTRO";

export interface Usuario {
  id: number;
  nome: string;
  email: string;
  perfil: Perfil;
  ativo: boolean;
}

export interface Categoria {
  id: number;
  nome: string;
  descricao?: string;
}

export interface Fornecedor {
  id: number;
  razaoSocial: string;
  cnpj?: string;
  inscricaoEstadual?: string;
  contato?: string;
  email?: string;
  telefone?: string;
  endereco?: Endereco;
  ativo?: boolean;
}

export interface Endereco {
  cep?: string;
  logradouro?: string;
  numero?: string;
  complemento?: string;
  bairro?: string;
  municipio?: string;
  codigoMunicipio?: string;
  uf?: string;
}

export interface Cliente {
  id: number;
  nome: string;
  cpfCnpj?: string;
  inscricaoEstadual?: string;
  indicadorIe: "CONTRIBUINTE" | "ISENTO" | "NAO_CONTRIBUINTE";
  contato?: string;
  telefone?: string;
  email?: string;
  prazoDias: number;
  limiteCredito: number;
  endereco?: Endereco;
  ativo: boolean;
}

export interface Empresa {
  razaoSocial: string;
  nomeFantasia?: string;
  cnpj: string;
  inscricaoEstadual?: string;
  regime: "MEI" | "SIMPLES_NACIONAL" | "SIMPLES_EXCESSO" | "REGIME_NORMAL";
  dataInicioAtividade: string;
  telefone?: string;
  email?: string;
  endereco?: Endereco;
}

export interface Produto {
  id: number;
  codigo: string;
  nome: string;
  descricao?: string;
  categoriaId?: number | null;
  categoriaNome?: string;
  unidadeMedida: string;
  estoqueAtual: number;
  /** Separado para pedidos confirmados. */
  estoqueReservado: number;
  /** Físico menos reservado: o que ainda pode ser vendido. */
  estoqueDisponivel: number;
  estoqueMinimo: number;
  precoCusto?: number | null;
  precoVenda?: number | null;
  unidadeCompra: string;
  fatorConversao: number;
  ncm?: string;
  cest?: string;
  origem: number;
  gtin?: string;
  sujeitoSt: boolean;
  pesoKg?: number | null;
  ativo: boolean;
}

export interface Movimentacao {
  id: number;
  tipo: TipoMovimentacao;
  motivo: MotivoMovimentacao;
  quantidade: number;
  valorTotal?: number | null;
  estoqueAntes: number;
  estoqueDepois: number;
  observacao?: string;
  /** Venda 12, NF-e 345, Inventário... */
  numeroDocumento?: string | null;
  produto: { id: number; nome: string; codigo: string };
  usuario: { id: number; nome: string };
  criadoEm: string;
}

export interface Romaneio {
  id: number;
  numero: string;
  tipo: TipoMovimentacao;
  status: StatusRomaneio;
  emitenteRazaoSocial: string;
  emitenteCnpj: string;
  destinatarioNome: string;
  destinatarioCnpjCpf?: string;
  dataEmissao: string;
  valorTotal: number;
  observacao?: string;
  itens: RomaneioItem[];
  criadoEm: string;
}

export interface RomaneioItem {
  id: number;
  produtoId?: number;
  descricao: string;
  quantidade: number;
  unidadeMedida: string;
  precoUnitario: number;
  valorTotal: number;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface DashboardResponse {
  estoque: {
    totalProdutos: number;
    produtosAtivos: number;
    produtosAbaixoDoMinimo: number;
    valorTotalEmEstoque: number;
  };
  alertasEstoqueMinimo: {
    id: number;
    codigo: string;
    nome: string;
    estoqueAtual: number;
    estoqueMinimo: number;
  }[];
}

export type PeriodoVendas = "DIAS_7" | "DIAS_30" | "MESES_12";

export interface VendasPeriodo {
  periodo: PeriodoVendas;
  inicio: string;
  fim: string;
  receita: number;
  vendas: number;
  valorMedio?: number | null;
  /** Nulo se a loja ainda não vendia no período anterior. */
  receitaAnterior?: number | null;
  receitaHoje: number;
  vendasHoje: number;
  serie: { inicio: string; receita: number; vendas: number }[];
  formas: { forma: FormaPagamento; receita: number }[];
  maisVendidos: { produtoId: number; nome: string; unidade: string; quantidade: number; receita: number }[];
}

export interface NotaEntradaResumo {
  id: number;
  chave: string;
  numero: number;
  serie: number;
  dataEmissao: string;
  fornecedorId: number;
  fornecedorNome: string;
  fornecedorCnpj?: string;
  valorTotal: number;
  status: StatusNotaEntrada;
  quantidadeItens: number;
  criadoEm: string;
}

export interface NotaEntradaItem {
  id: number;
  numero: number;
  codigoFornecedor: string;
  descricao: string;
  ncm?: string | null;
  cest?: string | null;
  gtin?: string | null;
  cfop: string;
  origem?: number | null;
  unidade: string;
  quantidade: number;
  valorUnitario: number;
  valorProdutos: number;
  custoTotal: number;
  produto?: {
    id: number;
    codigo: string;
    nome: string;
    unidadeMedida: string;
    unidadeCompra: string;
    fatorConversao: number;
  } | null;
  fator?: number | null;
}

export interface NotaEntrada {
  id: number;
  chave: string;
  numero: number;
  serie: number;
  dataEmissao: string;
  fornecedor: { id: number; razaoSocial: string; cnpj?: string };
  valorProdutos: number;
  valorTotal: number;
  status: StatusNotaEntrada;
  importadaPor: string;
  criadoEm: string;
  lancadaPor?: string | null;
  lancadaEm?: string | null;
  itens: NotaEntradaItem[];
}

export interface ComprasDoAno {
  ano: number;
  quantidadeNotas: number;
  valorTotal: number;
}

export interface InventarioResponse {
  ajustados: number;
  semDiferenca: number;
}

export type StatusVenda = "ORCAMENTO" | "CONFIRMADA" | "FATURADA" | "ENTREGUE" | "CANCELADA";
export type FormaPagamento = "DINHEIRO" | "PIX" | "DEBITO" | "CREDITO" | "PRAZO";
export type DocumentoVenda = "SEM_NOTA" | "NOTA_EXTERNA" | "NOTA_SISTEMA";

export interface VendaResumo {
  id: number;
  numero: number;
  status: StatusVenda;
  balcao: boolean;
  clienteNome?: string | null;
  formaPagamento: FormaPagamento;
  total: number;
  quantidadeItens: number;
  criadoEm: string;
  faturadoEm?: string | null;
}

export interface VendaItem {
  id: number;
  produto: { id: number; codigo: string; nome: string; unidadeMedida: string; gtin?: string | null };
  quantidade: number;
  precoUnitario: number;
  valorTotal: number;
  quantidadeDevolvida: number;
}

export interface Venda {
  id: number;
  numero: number;
  status: StatusVenda;
  balcao: boolean;
  cliente?: { id: number; nome: string; cpfCnpj?: string | null } | null;
  formaPagamento: FormaPagamento;
  prazoDias?: number | null;
  parcelas?: number | null;
  subtotal: number;
  desconto: number;
  total: number;
  valorDevolvido: number;
  validoAte?: string | null;
  observacao?: string | null;
  documento?: DocumentoVenda | null;
  chaveNota?: string | null;
  criadoPor: string;
  criadoEm: string;
  confirmadoEm?: string | null;
  faturadoEm?: string | null;
  entregueEm?: string | null;
  canceladoEm?: string | null;
  itens: VendaItem[];
}

export type StatusNotaFiscal = "PROCESSANDO" | "AUTORIZADA" | "REJEITADA" | "CANCELADA";
export type AmbienteFiscal = "PRODUCAO" | "HOMOLOGACAO" | "SIMULACAO";
export type FinalidadeNota = "VENDA" | "DEVOLUCAO";

export interface ConfiguracaoFiscal {
  ativo: boolean;
  provedor: string;
  ambiente?: AmbienteFiscal | null;
}

export interface NotaFiscalResumo {
  id: number;
  vendaId: number;
  vendaNumero: number;
  finalidade: FinalidadeNota;
  status: StatusNotaFiscal;
  ambiente: AmbienteFiscal;
  numero?: number | null;
  serie?: number | null;
  chave?: string | null;
  destinatario: string;
  valorTotal: number;
  mensagem?: string | null;
  criadoEm: string;
  autorizadaEm?: string | null;
}

export interface EventoNotaFiscal {
  id: number;
  tipo: "CANCELAMENTO" | "CARTA_CORRECAO";
  sequencia?: number | null;
  texto: string;
  mensagem?: string | null;
  temXml: boolean;
  temPdf: boolean;
  criadoPor: string;
  criadoEm: string;
}

export interface NotaFiscal {
  id: number;
  vendaId: number;
  finalidade: FinalidadeNota;
  status: StatusNotaFiscal;
  ambiente: AmbienteFiscal;
  provedor: string;
  numero?: number | null;
  serie?: number | null;
  chave?: string | null;
  protocolo?: string | null;
  destinatario: string;
  valorTotal: number;
  mensagem?: string | null;
  temDanfe: boolean;
  temXml: boolean;
  emailDestino?: string | null;
  emailEnviadoEm?: string | null;
  criadoPor: string;
  criadoEm: string;
  autorizadaEm?: string | null;
  canceladaEm?: string | null;
  eventos: EventoNotaFiscal[];
}

// ---------- financeiro ----------

export type MeioPagamento = "DINHEIRO" | "PIX" | "DEBITO" | "CREDITO" | "BOLETO" | "TRANSFERENCIA";
export type TipoMovimentoCaixa = "VENDA" | "RECEBIMENTO" | "DEVOLUCAO" | "ESTORNO" | "SUPRIMENTO" | "SANGRIA" | "PAGAMENTO";

export interface CaixaMovimento {
  id: number;
  tipo: TipoMovimentoCaixa;
  meio: MeioPagamento;
  valor: number;
  descricao: string;
  vendaId?: number | null;
  tituloId?: number | null;
  usuario: string;
  criadoEm: string;
}

export interface Caixa {
  id: number;
  status: "ABERTO" | "FECHADO";
  valorInicial: number;
  abertoPor: string;
  abertoEm: string;
  totalPorMeio: Partial<Record<MeioPagamento, number>>;
  dinheiroEsperado: number;
  valorContado?: number | null;
  diferenca?: number | null;
  observacao?: string | null;
  fechadoPor?: string | null;
  fechadoEm?: string | null;
  movimentos: CaixaMovimento[];
}

export type TipoTitulo = "RECEBER" | "PAGAR";
export type StatusTitulo = "ABERTO" | "PAGO" | "CANCELADO";

export interface BaixaTitulo {
  id: number;
  tipo: "PAGAMENTO" | "DEVOLUCAO";
  data: string;
  valor: number;
  juros: number;
  desconto: number;
  meio?: MeioPagamento | null;
  observacao?: string | null;
  usuario: string;
  criadoEm: string;
  estornadaEm?: string | null;
  estornadaPor?: string | null;
}

export interface Titulo {
  id: number;
  tipo: TipoTitulo;
  status: StatusTitulo;
  vencido: boolean;
  descricao: string;
  clienteId?: number | null;
  clienteNome?: string | null;
  fornecedorId?: number | null;
  fornecedorNome?: string | null;
  vendaId?: number | null;
  notaEntradaId?: number | null;
  parcela: number;
  totalParcelas: number;
  documento?: string | null;
  emissao: string;
  vencimento: string;
  valor: number;
  valorBaixado: number;
  saldo: number;
  quitadoEm?: string | null;
  criadoPor: string;
  criadoEm: string;
  baixas: BaixaTitulo[];
}

export interface ResumoTitulos {
  emAberto: number;
  vencido: number;
  venceEm7Dias: number;
}

// ---------- MEI ----------

export type FaixaMei = "NORMAL" | "ATENCAO" | "PERTO" | "PASSOU" | "PASSOU_MUITO";
export type FaixaCompras = "NORMAL" | "ATENCAO" | "PASSOU";

export interface MesMei {
  mes: number;
  semDocumento: number;
  comDocumento: number;
  devolucoes: number;
  receita: number;
  compras: number;
}

export interface PainelMei {
  ano: number;
  regime: string;
  inicioAtividade: string;
  anoDeInicio: boolean;
  mesInicial: number;
  meses: number;
  limiteAnual: number;
  fonteLimite: string;
  limiteDeOutroAno: boolean;
  limite: number;
  receita: number;
  percentual: number;
  faixa: FaixaMei;
  restante: number;
  projecao?: number | null;
  compras: number;
  percentualCompras?: number | null;
  regraComprasVale: boolean;
  faixaCompras: FaixaCompras;
  mensal: MesMei[];
}

// ---------- Gestão ----------

export type ClasseAbc = "A" | "B" | "C";

export interface ItemAnalise {
  produtoId: number;
  codigo: string;
  nome: string;
  unidade: string;
  categoria?: string | null;
  classe: ClasseAbc;
  quantidade: number;
  receita: number;
  participacao: number;
  acumulado: number;
  custo?: number | null;
  margem?: number | null;
  margemPercentual?: number | null;
  giro?: number | null;
  disponivel: number;
  coberturaDias?: number | null;
}

export interface ProdutoParado {
  produtoId: number;
  codigo: string;
  nome: string;
  unidade: string;
  estoque: number;
  valorEstoque?: number | null;
  ultimaVenda?: string | null;
  ultimaCompra?: string | null;
}

export interface AnaliseProdutos {
  inicio: string;
  fim: string;
  primeiraVenda?: string | null;
  receita: number;
  custo: number;
  margem: number;
  margemPercentual?: number | null;
  receitaSemCusto: number;
  classes: { classe: ClasseAbc; produtos: number; receita: number; participacao: number; margemPercentual?: number | null }[];
  produtos: ItemAnalise[];
  parados: ProdutoParado[];
  valorParado: number;
}

export interface ItemSugestao {
  produtoId: number;
  codigo: string;
  nome: string;
  unidade: string;
  motivo: "ABAIXO_DO_MINIMO" | "ACABOU" | "ACABA_ANTES";
  disponivel: number;
  minimo: number;
  vendaPorDia: number;
  coberturaDias?: number | null;
  quantidade: number;
  unidadeCompra: string;
  quantidadeCompra: number;
  fornecedorId?: number | null;
  fornecedorNome?: string | null;
  ultimoPreco?: number | null;
  ultimaCompra?: string | null;
  custoEstimado?: number | null;
}

export interface SugestaoCompra {
  dias: number;
  custoEstimado: number;
  itensSemPreco: number;
  itens: ItemSugestao[];
  acabamAntes: ItemSugestao[];
}
