import axios from "axios";
import Cookies from "js-cookie";

const api = axios.create({
  baseURL: process.env.NEXT_PUBLIC_API_URL,
});

api.interceptors.request.use((config) => {
  const token = Cookies.get("token");
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (res) => res,
  (error) => {
    // Senha errada também volta 401: nesse caso a tela de login mostra o aviso
    const tentativaDeLogin = error.config?.url === "/api/auth/login";
    if (error.response?.status === 401 && !tentativaDeLogin) {
      Cookies.remove("token");
      // Recarrega de propósito, para não sobrar dado da sessão expirada no cache
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.href = "/login";
    }
    return Promise.reject(error);
  }
);

export default api;
