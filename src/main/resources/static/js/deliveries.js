/**
 * ============================================================================
 * deliveries.js - 주문 배송 관리 공통 자바스크립트
 * ============================================================================
 *
 * [적용 화면]
 * - 관리자 배송 신청 목록 관리: /admin/deliveries (src/main/resources/templates/admin/deliveries.html)
 * - 판매자 배송 주문 관리: /seller/deliveries (src/main/resources/templates/seller/deliveries.html)
 *
 * [주요 기능]
 * 1. 엑셀 다운로드 모달 제어 (openExportModal, closeExportModal)
 * 2. 엑셀 일괄 등록 모달 제어 (openImportModal, closeImportModal)
 * 3. 엑셀 추출 컬럼 전체 선택/해제 (toggleAllColumns)
 * 4. 모달 배경 클릭 시 닫기 (handleBackdropClick)
 * 5. Stored DOM-XSS 방어용 HTML 특수문자 이스케이프 (escapeHtml)
 * 6. 배송 주문 삭제 확인 커스텀 모달 제어 (confirmOrderDelete, closeDeleteConfirmModal, handleDeleteModalBackdrop)
 * ============================================================================
 */

/* 1. 엑셀 다운로드 모달 제어 */
function openExportModal() {
    const modal = document.getElementById('exportModal');
    if (modal) modal.classList.add('active');
}

function closeExportModal() {
    const modal = document.getElementById('exportModal');
    if (modal) modal.classList.remove('active');
}

/* 2. 엑셀 일괄 등록 모달 제어 */
function openImportModal() {
    const modal = document.getElementById('importModal');
    if (modal) modal.classList.add('active');
}

function closeImportModal() {
    const modal = document.getElementById('importModal');
    if (modal) modal.classList.remove('active');
}

/* 3. 모달 배경 클릭 시 닫기 */
function handleBackdropClick(event, modalId) {
    if (event.target.id === modalId) {
        document.getElementById(modalId).classList.remove('active');
    }
}

/* 4. 엑셀 컬럼 전체 선택 / 해제 */
function toggleAllColumns(master) {
    const checks = document.querySelectorAll('.col-check');
    checks.forEach(c => c.checked = master.checked);
}

/* 5. Stored DOM-XSS 방지용 HTML 엔티티 이스케이프 */
function escapeHtml(str) {
    if (!str) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

/* 6. 주문 삭제 확인 모달 (역할별 액션 URL 대응: deleteUrlPrefix 파라미터 옵션 지원) */
function confirmOrderDelete(orderId, status, goodsName, customUrlPrefix) {
    const form = document.getElementById('deleteOrderForm');
    // 기본값은 현재 페이지 URL 경로에 따라 /admin/deliveries 또는 /seller/deliveries 자동 판별
    const prefix = customUrlPrefix || (window.location.pathname.startsWith('/admin') ? '/admin/deliveries' : '/seller/deliveries');
    form.action = prefix + '/' + encodeURIComponent(orderId) + '/delete';

    const iconEl = document.getElementById('deleteModalIcon');
    const titleEl = document.getElementById('deleteModalTitle');
    const subEl = document.getElementById('deleteModalSub');
    const descEl = document.getElementById('deleteModalDesc');

    const safeOrderId = escapeHtml(orderId);
    const safeGoodsName = escapeHtml(goodsName || '굿즈');
    const safeStatus = escapeHtml(status);

    if (status !== 'DELIVERED') {
        iconEl.textContent = '⚠️';
        titleEl.textContent = '아직 배송완료되지 않았습니다';
        subEl.textContent = '삭제하시겠습니까?';
        subEl.style.display = 'block';
        descEl.innerHTML = '주문번호 <strong>#' + safeOrderId + '</strong> (' + safeGoodsName + ')<br>현재 상태: <strong>' + safeStatus + '</strong>';
    } else {
        iconEl.textContent = '🗑️';
        titleEl.textContent = '배송 주문을 삭제하시겠습니까?';
        subEl.style.display = 'none';
        descEl.innerHTML = '주문번호 <strong>#' + safeOrderId + '</strong> (' + safeGoodsName + ')<br>삭제된 주문 정보는 복구할 수 없습니다.';
    }

    const modal = document.getElementById('deleteConfirmModal');
    if (modal) modal.classList.add('active');
}

function closeDeleteConfirmModal() {
    const modal = document.getElementById('deleteConfirmModal');
    if (modal) modal.classList.remove('active');
}

function handleDeleteModalBackdrop(event) {
    if (event.target.id === 'deleteConfirmModal') {
        closeDeleteConfirmModal();
    }
}

/* 7. 사용자 피드백 열람 모달 제어 */
function openFeedbackModal(orderId, applicant, goodsName, feedback) {
    const metaEl = document.getElementById('feedbackModalMeta');
    const contentEl = document.getElementById('feedbackModalContent');

    const safeOrderId = escapeHtml(orderId);
    const safeApplicant = escapeHtml(applicant || '익명');
    const safeGoodsName = escapeHtml(goodsName || '굿즈');

    if (metaEl) {
        metaEl.innerHTML = '주문번호 <strong>#' + safeOrderId + '</strong> · 신청자: <strong>' + safeApplicant + '</strong><br>' + safeGoodsName;
    }
    if (contentEl) {
        contentEl.textContent = feedback || '';
    }

    const modal = document.getElementById('feedbackModal');
    if (modal) modal.classList.add('active');
}

function closeFeedbackModal() {
    const modal = document.getElementById('feedbackModal');
    if (modal) modal.classList.remove('active');
}

function handleFeedbackModalBackdrop(event) {
    if (event.target.id === 'feedbackModal') {
        closeFeedbackModal();
    }
}

/* 8. 모바일 5페이지 단위 블록 페이지네이션 (1~5 <-> 6~10) */
(function initResponsivePagination() {
    const MOBILE_BREAKPOINT = 768;
    const BLOCK_SIZE = 5;

    function updatePagination() {
        const pagination = document.querySelector('.pagination');
        if (!pagination) return;

        const allLinks = Array.from(pagination.querySelectorAll('.page-link'));
        const numericLinks = [];
        let prevLink = null;
        let nextLink = null;

        allLinks.forEach(link => {
            const text = link.textContent.trim();
            if (/^\d+$/.test(text)) {
                numericLinks.push(link);
            } else if (text.includes('이전')) {
                prevLink = link;
            } else if (text.includes('다음')) {
                nextLink = link;
            }
        });

        if (numericLinks.length === 0) return;

        // 원본 href 보존 (PC 뷰 복원용)
        if (prevLink && !prevLink.dataset.origHref) {
            prevLink.dataset.origHref = prevLink.getAttribute('href') || '';
        }
        if (nextLink && !nextLink.dataset.origHref) {
            nextLink.dataset.origHref = nextLink.getAttribute('href') || '';
        }

        const isMobile = window.innerWidth <= MOBILE_BREAKPOINT;

        if (!isMobile) {
            numericLinks.forEach(link => { link.style.display = ''; });
            if (prevLink) {
                prevLink.style.display = '';
                prevLink.setAttribute('href', prevLink.dataset.origHref);
            }
            if (nextLink) {
                nextLink.style.display = '';
                nextLink.setAttribute('href', nextLink.dataset.origHref);
            }
            return;
        }

        // 현재 활성 페이지 인덱스 (0-based)
        let activeIdx = numericLinks.findIndex(link => link.classList.contains('active'));
        if (activeIdx < 0) activeIdx = 0;

        const blockStart = Math.floor(activeIdx / BLOCK_SIZE) * BLOCK_SIZE;
        const blockEnd = Math.min(blockStart + BLOCK_SIZE - 1, numericLinks.length - 1);

        numericLinks.forEach((link, idx) => {
            link.style.display = (idx >= blockStart && idx <= blockEnd) ? '' : 'none';
        });

        // 이전 5페이지 블록 이동 (예: 6~10 -> 5페이지)
        if (prevLink) {
            if (blockStart > 0) {
                prevLink.style.display = '';
                prevLink.setAttribute('href', numericLinks[blockStart - 1].getAttribute('href'));
            } else {
                prevLink.style.display = 'none';
            }
        }

        // 다음 5페이지 블록 이동 (예: 1~5 -> 6페이지)
        if (nextLink) {
            if (blockEnd < numericLinks.length - 1) {
                nextLink.style.display = '';
                nextLink.setAttribute('href', numericLinks[blockEnd + 1].getAttribute('href'));
            } else {
                nextLink.style.display = 'none';
            }
        }
    }

    document.addEventListener('DOMContentLoaded', updatePagination);
    window.addEventListener('resize', updatePagination);
})();

