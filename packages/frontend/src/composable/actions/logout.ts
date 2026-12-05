import { ROUTES_NAMES } from '@/routes';
import { useAuthStore } from '@/stores/auth';
import { useRouter } from 'vue-router';

export const useLogout = () => {
  const router = useRouter();
  const { logout } = useAuthStore();

  const logOutHandler = async () => {
    logout();
    // Use replace instead of push to prevent going back to authenticated pages
    await router.replace({ name: ROUTES_NAMES.signIn });
  };

  return logOutHandler;
};
