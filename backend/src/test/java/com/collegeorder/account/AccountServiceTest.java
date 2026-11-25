package com.collegeorder.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.collegeorder.account.dto.ChangePasswordRequest;
import com.collegeorder.auth.AuthService;
import com.collegeorder.common.BizException;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 改密码必须同时吊销该账号的全部刷新令牌。
 *
 * <p>这是安全语义而不是附属功能：只换哈希的话，泄露出去的刷新令牌在 7 天有效期内
 * 仍能持续换新，用户改完密码等于没改。这里盯住行为，防止将来被顺手删掉。
 */
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthService authService;

    @InjectMocks
    private AccountService accountService;

    private static final Long ACCOUNT_ID = 5L;

    @Test
    @DisplayName("改密码成功后吊销全部会话")
    void changePasswordRevokesAllSessions() {
        Account account = account();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("old-pass", account.getPasswordHash())).thenReturn(true);
        when(passwordEncoder.matches("new-pass", account.getPasswordHash())).thenReturn(false);
        when(passwordEncoder.encode("new-pass")).thenReturn("$2a$10$newhash");

        accountService.changePassword(ACCOUNT_ID, new ChangePasswordRequest("old-pass", "new-pass"));

        assertEquals("$2a$10$newhash", account.getPasswordHash());
        verify(accountRepository).save(account);
        verify(authService).logoutAll(ACCOUNT_ID);
    }

    @Test
    @DisplayName("原密码不正确时既不落库也不吊销会话")
    void wrongOldPasswordChangesNothing() {
        Account account = account();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        BizException ex = assertThrows(BizException.class, () ->
                accountService.changePassword(ACCOUNT_ID, new ChangePasswordRequest("wrong", "new-pass")));

        assertEquals("原密码不正确", ex.getMessage());
        verify(accountRepository, never()).save(any());
        verify(authService, never()).logoutAll(any());
    }

    @Test
    @DisplayName("新旧密码相同时拒绝，且不吊销会话")
    void samePasswordRejected() {
        Account account = account();
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);

        BizException ex = assertThrows(BizException.class, () ->
                accountService.changePassword(ACCOUNT_ID, new ChangePasswordRequest("same-pass", "same-pass")));

        assertEquals("新密码不能与原密码相同", ex.getMessage());
        verify(authService, never()).logoutAll(any());
    }

    private Account account() {
        Account account = new Account();
        account.setId(ACCOUNT_ID);
        account.setUsername("student1");
        account.setPasswordHash("$2a$10$oldhash");
        account.setNickname("小明");
        account.setRole(AccountRole.STUDENT);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
