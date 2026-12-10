import os
import gc
import json
import shutil
import hashlib
import threading
from concurrent.futures import ThreadPoolExecutor
from collections import defaultdict
import tkinter as tk
from tkinter import ttk, filedialog, messagebox, scrolledtext

# محاولة استيراد PyMuPDF للتعامل مع ملفات PDF
try:
    import fitz  # PyMuPDF
    PYMUPDF_AVAILABLE = True
except ImportError:
    PYMUPDF_AVAILABLE = False

RULE_TYPES = ("كلمات مفتاحية في الاسم", "امتدادات الملفات", "جزء من المسار")
UNMATCHED_KEEP = "إبقاء الملفات غير المطابقة في مكانها"
UNMATCHED_OTHER = "نقل الملفات غير المطابقة إلى مجلد Other_Files"


# =========================================================================
# ويدجت لاختيار عدة مجلدات في نفس الوقت
# =========================================================================
class MultiFolderPicker(ttk.LabelFrame):
    """يسمح بإضافة أكثر من مجلد، ويعالجهم البرنامج جميعًا في نفس العملية."""

    def __init__(self, master, title, log_fn=None):
        super().__init__(master, text=title, padding=8)
        self.log_fn = log_fn or (lambda msg: None)
        self.listbox = tk.Listbox(self, height=4, selectmode=tk.EXTENDED)
        self.listbox.pack(side=tk.RIGHT, fill=tk.BOTH, expand=True, padx=(0, 6))

        btns = ttk.Frame(self)
        btns.pack(side=tk.LEFT, fill=tk.Y)
        ttk.Button(btns, text="➕ إضافة مجلد", command=self.add_folder).pack(fill=tk.X, pady=2)
        ttk.Button(btns, text="➖ إزالة المحدد", command=self.remove_selected).pack(fill=tk.X, pady=2)
        ttk.Button(btns, text="🗑️ تفريغ القائمة", command=self.clear_all).pack(fill=tk.X, pady=2)

    def add_folder(self):
        folder = filedialog.askdirectory(title="اختر مجلدًا للإضافة")
        if folder and folder not in self.listbox.get(0, tk.END):
            self.listbox.insert(tk.END, folder)
        elif folder:
            self.log_fn(f"[!] المجلد موجود بالفعل في القائمة: {folder}")

    def remove_selected(self):
        for index in reversed(self.listbox.curselection()):
            self.listbox.delete(index)

    def clear_all(self):
        self.listbox.delete(0, tk.END)

    def get_folders(self):
        return list(self.listbox.get(0, tk.END))


class DataEngineeringApp(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("منظومة إدارة وهندسة الملفات الذكية - Data Engineering Hub")
        self.geometry("1000x720")
        self.minsize(860, 600)

        self.style = ttk.Style()
        self.style.theme_use("clam")

        # حدث الإيقاف العام: يوقف أي عملية جارية بأمان
        self.stop_event = threading.Event()
        self.worker_busy = threading.Lock()

        self.create_header()
        self.create_console()
        self.create_tabs()

    # ---------------------------------------------------------------------
    # الشريط العلوي + أزرار التحكم العامة (إيقاف / بدء عملية جديدة)
    # ---------------------------------------------------------------------
    def create_header(self):
        header_frame = ttk.Frame(self, padding=10)
        header_frame.pack(fill=tk.X)
        title_label = ttk.Label(
            header_frame,
            text="منظومة الأرشفة الذكية ومعالجة البيانات",
            font=("Arial", 16, "bold"),
            foreground="#1e3d59"
        )
        title_label.pack(side=tk.RIGHT, padx=10)

        self.stop_btn = ttk.Button(
            header_frame, text="⏹ إيقاف العملية الحالية",
            command=self.request_stop, state=tk.DISABLED
        )
        self.stop_btn.pack(side=tk.LEFT, padx=5)

        self.new_op_btn = ttk.Button(
            header_frame, text="🔄 بدء عملية جديدة",
            command=self.start_new_operation
        )
        self.new_op_btn.pack(side=tk.LEFT, padx=5)

    def request_stop(self):
        """يطلب الإيقاف من كافة الخيوط العاملة، ثم يحذف المجلدات الفارغة الناتجة إذا طُلب ذلك."""
        self.stop_event.set()
        self.log("[⏹] تم طلب الإيقاف... سيتم إنهاء العملية الحالية بأمان.")
        if getattr(self, "cleanup_empty_after_stop", False):
            threading.Thread(target=self._stop_cleanup_empty, daemon=True).start()

    def _stop_cleanup_empty(self):
        # انتظار انتهاء الخيوط قصيرة العمر
        import time
        time.sleep(1.0)
        roots = getattr(self, "active_roots", [])
        removed = 0
        for root in roots:
            removed += self._delete_empty_dirs(root)
        if removed:
            self.log(f"[🧹] بعد الإيقاف: تم حذف {removed} مجلد فارغ.")
        self.cleanup_empty_after_stop = False

    def start_new_operation(self):
        """إعادة تعيين حالة الإيقاف والبدء من جديد."""
        if self.worker_busy.locked() and not self.stop_event.is_set():
            self.log("[!] توجد عملية جارية. اضغط 'إيقاف' أولًا ثم 'بدء عملية جديدة'.")
            return
        self.stop_event.clear()
        self.active_roots = []
        self.log("[🔄] تمت إعادة التعيين. يمكنك الآن بدء عملية جديدة.")

    def set_busy(self, busy):
        if busy:
            self.worker_busy.acquire()
            self.stop_btn.configure(state=tk.NORMAL)
        else:
            if self.worker_busy.locked():
                self.worker_busy.release()
            self.stop_btn.configure(state=tk.DISABLED)

    def create_tabs(self):
        self.notebook = ttk.Notebook(self)
        self.notebook.pack(fill=tk.BOTH, expand=True, padx=10, pady=5)

        self.tab_dedup = ttk.Frame(self.notebook, padding=15)
        self.notebook.add(self.tab_dedup, text=" 🗑️ إزالة التكرارات ")
        self.setup_dedup_tab()

        self.tab_sort = ttk.Frame(self.notebook, padding=15)
        self.notebook.add(self.tab_sort, text=" 📂 الفرز والتصنيف ")
        self.setup_sort_tab()

        self.tab_pdf = ttk.Frame(self.notebook, padding=15)
        self.notebook.add(self.tab_pdf, text=" 📄 معالجة الـ PDF ")
        self.setup_pdf_tab()

        self.tab_cleanup = ttk.Frame(self.notebook, padding=15)
        self.notebook.add(self.tab_cleanup, text=" 🧹 التنظيف والتسطيح ")
        self.setup_cleanup_tab()

        self.tab_rules = ttk.Frame(self.notebook, padding=15)
        self.notebook.add(self.tab_rules, text=" 🧭 فرز حسب قواعد مخصصة ")
        self.setup_rules_tab()

    def create_console(self):
        console_frame = ttk.LabelFrame(self, text="سجل العمليات المباشر (Console Log)", padding=5)
        console_frame.pack(side=tk.BOTTOM, fill=tk.X, expand=False, padx=10, pady=10)

        self.log_area = scrolledtext.ScrolledText(console_frame, height=6, font=("Courier", 10), state='disabled')
        self.log_area.pack(fill=tk.BOTH, expand=True)

    def log(self, text):
        """كتابة الرسائل في شاشة السجل بأمان عبر الخيوط."""
        self.after(0, lambda: self._append_log(text))

    def _append_log(self, text):
        self.log_area.configure(state='normal')
        self.log_area.insert(tk.END, text + "\n")
        self.log_area.see(tk.END)
        self.log_area.configure(state='disabled')

    def run_in_thread(self, target_function, *args):
        if self.worker_busy.locked() and not self.stop_event.is_set():
            self.log("[!] توجد عملية جارية بالفعل. انتظر انتهاءها أو اضغط إيقاف.")
            return
        thread = threading.Thread(target=self._worker_wrapper, args=(target_function,) + args, daemon=True)
        thread.start()

    def _worker_wrapper(self, target_function, *args):
        self.set_busy(True)
        try:
            target_function(*args)
        except Exception as e:
            self.log(f"[!] خطأ غير متوقع: {e}")
        finally:
            if self.stop_event.is_set():
                self.log("[⏹] تم إيقاف العملية.")
            gc.collect()
            self.set_busy(False)

    # ---------------------------------------------------------------------
    # أدوات مساعدة مشتركة
    # ---------------------------------------------------------------------
    @staticmethod
    def iter_files(roots, recursive=True):
        """توليد مسارات كل الملفات عبر عدة جذور باستخدام scandir (أسرع من os.walk).
        عند recursive=False يقتصر على الملفات المباشرة في الجذور فقط."""
        if not recursive:
            for root in roots:
                try:
                    with os.scandir(root) as it:
                        for entry in it:
                            try:
                                if entry.is_file(follow_symlinks=False) and not entry.is_symlink():
                                    yield entry.path
                            except OSError:
                                continue
                except OSError:
                    continue
            return
        stack = list(roots)
        while stack:
            current = stack.pop()
            try:
                with os.scandir(current) as it:
                    for entry in it:
                        try:
                            if entry.is_symlink():
                                continue
                            if entry.is_dir(follow_symlinks=False):
                                stack.append(entry.path)
                            elif entry.is_file(follow_symlinks=False):
                                yield entry.path
                        except OSError:
                            continue
            except OSError:
                continue

    @staticmethod
    def partial_hash(path):
        """بصمة سريعة (أول 8 كيلوبايت + طول الملف) للفرشاة الأولية فقط."""
        hasher = hashlib.md5()
        with open(path, 'rb') as f:
            hasher.update(f.read(8192))
        sz = os.path.getsize(path)
        hasher.update(str(sz).encode())
        return hasher.hexdigest()

    @staticmethod
    def full_hash(path):
        """بصمة كاملة للمحتوى (BLAKE2b 128-bit). المقارنة النهائية تعتمد على المحتوى فقط
        وليس على الاسم أو الحجم أو التاريخ."""
        hasher = hashlib.blake2b(digest_size=32)
        with open(path, 'rb') as f:
            while chunk := f.read(1048576):
                hasher.update(chunk)
        return hasher.hexdigest()

    def parallel_map(self, func, items, desc):
        """تنفيذ func على عناصر بشكل متوازٍ مع فحص زر الإيقاف."""
        results = []
        workers = min(8, (os.cpu_count() or 4) + 2)
        done = 0
        total = len(items)
        with ThreadPoolExecutor(max_workers=workers) as pool:
            futures = {pool.submit(func, item): item for item in items}
            for future in futures:
                pass
            for future, item in futures.items():
                if self.stop_event.is_set():
                    pool.shutdown(wait=False, cancel_futures=True)
                    self.log("[⏹] أوقف المستخدم العملية أثناء المعالجة المتوازية.")
                    return None
                try:
                    results.append((item, future.result()))
                except Exception:
                    results.append((item, None))
                done += 1
                if done % 200 == 0 or done == total:
                    self.log(f"[…] {desc}: {done}/{total}")
        return results

    def _delete_empty_dirs(self, target_dir, keep=()):
        """حذف كل المجلدات الفارغة الفرعية (بما فيها المتداخلة) مع دعم الإيقاف."""
        deleted = 0
        keep_abs = {os.path.abspath(k) for k in keep}
        for root, dirs, files in os.walk(target_dir, topdown=False):
            if root == target_dir:
                continue
            if self.stop_event.is_set():
                break
            try:
                if os.path.abspath(root) in keep_abs:
                    continue
                if not os.listdir(root):
                    os.rmdir(root)
                    deleted += 1
            except OSError:
                continue
        return deleted

    def _auto_empty_after(self, roots, var):
        """حذف المجلدات الفارغة تلقائيًا بعد اكتمال العملية إذا كان الخيار مفعلاً."""
        if var.get() and not self.stop_event.is_set():
            removed = 0
            for r in roots:
                removed += self._delete_empty_dirs(r)
            if removed:
                self.log(f"[🧹] تم حذف {removed} مجلد فارغ بعد اكتمال العملية.")

    # =========================================================================
    # 1. تبويب إزالة التكرارات (Deduplication)
    # =========================================================================
    def setup_dedup_tab(self):
        desc = ttk.Label(
            self.tab_dedup,
            text="فحص متعدد المراحل عبر عدة مجلدات في نفس الوقت: الحجم -> بصمة سريعة -> بصمة كاملة BLAKE2b للمحتوى (وليس الاسم أو الحجم) للتأكد 100% من التطابق.",
            wraplength=780
        )
        desc.pack(anchor="ne", pady=5)

        self.dedup_picker = MultiFolderPicker(self.tab_dedup, "المجلدات المطلوب فحصها معًا (يمكن إضافة أكثر من مجلد)", self.log)
        self.dedup_picker.pack(fill=tk.BOTH, expand=True, pady=8)

        options_frame = ttk.Frame(self.tab_dedup)
        options_frame.pack(fill=tk.X, pady=5)

        self.dedup_recursive_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            options_frame,
            text="تضمين المجلدات الفرعية (فحص كل المحتويات المتداخلة)",
            variable=self.dedup_recursive_var
        ).pack(anchor="ne")

        self.dedup_auto_empty_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            options_frame,
            text="حذف المجلدات الفارغة تلقائيًا بعد إزالة المكررات",
            variable=self.dedup_auto_empty_var
        ).pack(anchor="ne")

        self.dedup_stop_empty_var = tk.BooleanVar(value=False)
        ttk.Checkbutton(
            options_frame,
            text="عند الضغط على إيقاف: احذف المجلدات الفارغة الناتجة",
            variable=self.dedup_stop_empty_var
        ).pack(anchor="ne")

        ttk.Button(
            self.tab_dedup,
            text="🚀 بدء فحص وحذف المكررات من كل المجلدات المحددة",
            command=lambda: self.run_in_thread(self.worker_dedup)
        ).pack(anchor="e", pady=10)

    def worker_dedup(self):
        roots = self.dedup_picker.get_folders()
        roots = [r for r in roots if os.path.isdir(r)]
        if not roots:
            self.log("[-] يرجى إضافة مجلد واحد صالح على الأقل.")
            return

        self.cleanup_empty_after_stop = self.dedup_stop_empty_var.get()
        self.active_roots = roots
        self.log(f"[+] بدء فحص التكرارات عبر {len(roots)} مجلد في نفس الوقت:")
        for r in roots:
            self.log(f"    • {r}")

        # المرحلة 1: مطابقة الحجم
        recursive = self.dedup_recursive_var.get()
        size_map = defaultdict(list)
        count = 0
        for p in self.iter_files(roots, recursive=recursive):
            if self.stop_event.is_set():
                self.log("[⏹] أوقف المستخدم العملية.")
                return
            try:
                sz = os.path.getsize(p)
                if sz > 0:
                    size_map[sz].append(p)
            except OSError:
                continue
            count += 1
            if count % 2000 == 0:
                self.log(f"[…] فحص الحجم: {count} ملف حتى الآن...")
        self.log(f"[✓] تمت مسح {count} ملف.")

        candidates = [p for paths in size_map.values() if len(paths) > 1 for p in paths]
        size_map.clear()
        gc.collect()
        if not candidates:
            self.log("[✓] لا توجد أي ملفات مكررة (لا يوجد ملفان بنفس الحجم).")
            return

        # المرحلة 2: بصمة سريعة متوازية
        self.log(f"[…] البصمة السريعة لـ {len(candidates)} مرشح محتمل...")
        sample_results = self.parallel_map(self.partial_hash, candidates, "بصمة سريعة")
        if sample_results is None:
            return

        sample_map = defaultdict(list)
        for p, h in sample_results:
            if h:
                sample_map[h].append(p)
        full_candidates = [p for paths in sample_map.values() if len(paths) > 1 for p in paths]
        sample_map.clear()
        sample_results.clear()
        if not full_candidates:
            self.log("[✓] لا توجد مكررات حقيقية (المرشحون اختلفوا في المحتوى).")
            return

        # المرحلة 3: بصمة كاملة للمحتوى (BLAKE2b) متوازية - المقارنة بالمحتوى فقط
        self.log(f"[…] البصمة الكاملة (BLAKE2b) لـ {len(full_candidates)} ملف...")
        full_results = self.parallel_map(self.full_hash, full_candidates, "بصمة كاملة")
        if full_results is None:
            return

        full_map = defaultdict(list)
        for p, h in full_results:
            if h:
                full_map[h].append(p)

        deleted_count = 0
        reclaimed_bytes = 0
        for h, paths in full_map.items():
            if len(paths) > 1:
                paths.sort(key=lambda x: (len(x), x))
                for dup in paths[1:]:
                    if self.stop_event.is_set():
                        break
                    try:
                        sz = os.path.getsize(dup)
                        os.remove(dup)
                        reclaimed_bytes += sz
                        deleted_count += 1
                        self.log(f"[-] تم حذف المكرر: {os.path.basename(dup)}")
                    except OSError as e:
                        self.log(f"[!] خطأ أثناء حذف {dup}: {e}")

        saved_mb = reclaimed_bytes / (1024 * 1024)
        self.log(f"[🎉] اكتملت إزالة التكرارات: تم حذف {deleted_count} ملف مكرر، وتوفير {saved_mb:.2f} ميجابايت.")

        # حذف المجلدات الفارغة تلقائيًا إذا اختار المستخدم ذلك
        self._auto_empty_after(roots, self.dedup_auto_empty_var)

    # =========================================================================
    # 2. تبويب الفرز والتصنيف (Categorization)
    # =========================================================================
    def setup_sort_tab(self):
        desc = ttk.Label(
            self.tab_sort,
            text="تصنيف الملفات تلقائيًا في كل مجلد من المجلدات المحددة إلى مجلدات رئيسية (المستندات القانونية والهويات، الميديا والماسح الضوئي، والملفات العامة).",
            wraplength=780
        )
        desc.pack(anchor="ne", pady=5)

        self.sort_picker = MultiFolderPicker(self.tab_sort, "المجلدات المطلوب فرزها معًا", self.log)
        self.sort_picker.pack(fill=tk.BOTH, expand=True, pady=8)

        sort_options = ttk.Frame(self.tab_sort)
        sort_options.pack(fill=tk.X, pady=5)

        self.sort_recursive_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            sort_options,
            text="تضمين المجلدات الفرعية (جمع وفرز كل الملفات المتداخلة إلى مجلدات التصنيف في الجذر)",
            variable=self.sort_recursive_var
        ).pack(anchor="ne")

        self.sort_auto_empty_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            sort_options,
            text="حذف المجلدات الفارغة تلقائيًا بعد الفرز",
            variable=self.sort_auto_empty_var
        ).pack(anchor="ne")

        ttk.Button(
            self.tab_sort,
            text="🚀 بدء الفرز والتصنيف الذكي لكل المجلدات",
            command=lambda: self.run_in_thread(self.worker_sort)
        ).pack(anchor="e", pady=10)

    def worker_sort(self):
        roots = [r for r in self.sort_picker.get_folders() if os.path.isdir(r)]
        if not roots:
            self.log("[-] يرجى إضافة مجلد واحد صالح على الأقل.")
            return

        self.active_roots = roots
        recursive = self.sort_recursive_var.get()
        legal_keywords = ["حكم", "طعن", "قضية", "استئناف", "نقض", "دعوى", "عقد", "هوية", "جواز", "توكيل", "مذكرة"]
        media_exts = {".jpg", ".jpeg", ".png", ".bmp", ".tif", ".tiff", ".mp4", ".mp3", ".wav"}

        for target_dir in roots:
            if self.stop_event.is_set():
                return
            self.log(f"[+] بدء فرز وتصنيف محتويات: {target_dir}")
            dir_legal = os.path.join(target_dir, "Legal_and_IDs")
            dir_media = os.path.join(target_dir, "Media_and_Scans")
            dir_general = os.path.join(target_dir, "General_Files")

            for d in [dir_legal, dir_media, dir_general]:
                os.makedirs(d, exist_ok=True)

            moved_count = 0
            # جمع الملفات: من الجذر فقط أو من كل المجلدات الفرعية
            if recursive:
                file_entries = [p for p in self.iter_files([target_dir], recursive=True)]
            else:
                try:
                    file_entries = [e.path for e in os.scandir(target_dir)
                                    if e.is_file(follow_symlinks=False) and not e.is_symlink()]
                except OSError as e:
                    self.log(f"[!] تعذر فتح {target_dir}: {e}")
                    continue

            for src in file_entries:
                if self.stop_event.is_set():
                    return
                item = os.path.basename(src)
                # عدم فرز الملفات الموجودة أصلاً داخل مجلدات التصنيف
                parent = os.path.dirname(src)
                if parent in (dir_legal, dir_media, dir_general):
                    continue
                _, ext = os.path.splitext(item.lower())
                name_lower = item.lower()

                if any(k in name_lower for k in legal_keywords):
                    dest = os.path.join(dir_legal, item)
                elif ext in media_exts or "scan" in name_lower or "صورة" in name_lower:
                    dest = os.path.join(dir_media, item)
                else:
                    dest = os.path.join(dir_general, item)

                # تجنب التصادم في الأسماء عند الجمع من مجلدات متعددة
                if os.path.exists(dest):
                    base, ext2 = os.path.splitext(item)
                    dest = os.path.join(os.path.dirname(dest), f"{base}_{hashlib.md5(src.encode()).hexdigest()[:6]}{ext2}")

                try:
                    shutil.move(src, dest)
                    moved_count += 1
                except Exception as e:
                    self.log(f"[!] خطأ في نقل {item}: {e}")

            self.log(f"[✓] تم فرز {moved_count} ملف بنجاح في: {target_dir}")

            # حذف المجلدات الفارغة الناتجة عن الفرز
            if self.sort_auto_empty_var.get() and not self.stop_event.is_set():
                keep = [dir_legal, dir_media, dir_general]
                removed = self._delete_empty_dirs(target_dir, keep=keep)
                if removed:
                    self.log(f"[🧹] تم حذف {removed} مجلد فارغ بعد الفرز في: {target_dir}")

    # =========================================================================
    # 3. تبويب معالجة ملفات PDF (Merge & Extract)
    # =========================================================================
    def setup_pdf_tab(self):
        desc = ttk.Label(
            self.tab_pdf,
            text="أدوات معالجة الـ PDF على عدة مجلدات معًا: دمج ملفات كل مجلد فرعي في ملف واحد مجمع، أو استخراج النصوص وتحويلها لملفات TXT نقية.",
            wraplength=780
        )
        desc.pack(anchor="ne", pady=5)

        self.pdf_picker = MultiFolderPicker(self.tab_pdf, "المجلدات المطلوب معالجتها معًا", self.log)
        self.pdf_picker.pack(fill=tk.BOTH, expand=True, pady=8)

        pdf_options = ttk.Frame(self.tab_pdf)
        pdf_options.pack(fill=tk.X, pady=5)

        self.pdf_recursive_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            pdf_options,
            text="تضمين المجلدات الفرعية",
            variable=self.pdf_recursive_var
        ).pack(anchor="ne")

        self.pdf_auto_empty_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            pdf_options,
            text="حذف المجلدات الفارغة تلقائيًا بعد المعالجة",
            variable=self.pdf_auto_empty_var
        ).pack(anchor="ne")

        actions_frame = ttk.Frame(self.tab_pdf)
        actions_frame.pack(anchor="e", pady=10)

        ttk.Button(
            actions_frame,
            text="دمج ملفات كل مجلد فرعي في PDF مجمع",
            command=lambda: self.run_in_thread(self.worker_pdf_merge)
        ).pack(side=tk.LEFT, padx=5)

        ttk.Button(
            actions_frame,
            text="استخراج النصوص السريع إلى ملفات TXT",
            command=lambda: self.run_in_thread(self.worker_pdf_to_txt)
        ).pack(side=tk.LEFT, padx=5)

    def _pdf_roots(self):
        roots = [r for r in self.pdf_picker.get_folders() if os.path.isdir(r)]
        if not roots:
            self.log("[-] يرجى إضافة مجلد واحد صالح على الأقل.")
            return []
        self.active_roots = roots
        if not PYMUPDF_AVAILABLE:
            self.log("[-] مكتبة PyMuPDF غير مثبتة. يرجى تثبيتها عبر: pip install pymupdf")
            return []
        return roots

    def worker_pdf_merge(self):
        roots = self._pdf_roots()
        if not roots:
            return

        self.log(f"[+] بدء فحص ودمج ملفات PDF داخل مجلدات: {len(roots)} مجلد")
        merged_count = 0
        for target_dir in roots:
            if self.stop_event.is_set():
                return
            for root, dirs, files in os.walk(target_dir):
                if self.stop_event.is_set():
                    return
                if not self.pdf_recursive_var.get() and root != target_dir:
                    dirs[:] = []
                    continue
                pdf_files = [f for f in files if f.lower().endswith(".pdf") and not f.endswith("_مدمج.pdf")]
                if len(pdf_files) > 1:
                    pdf_files.sort()
                    folder_name = os.path.basename(root)
                    merged_output = os.path.join(root, f"{folder_name}_مدمج.pdf")
                    doc_merged = fitz.open()

                    for pdf in pdf_files:
                        try:
                            p_path = os.path.join(root, pdf)
                            with fitz.open(p_path) as d:
                                doc_merged.insert_pdf(d)
                        except Exception as e:
                            self.log(f"[!] خطأ في ضم {pdf}: {e}")

                    doc_merged.save(merged_output)
                    doc_merged.close()
                    merged_count += 1
                    self.log(f"[✓] تم إنشاء ملف مدمج: {os.path.basename(merged_output)} ({len(pdf_files)} ملفات)")

        self.log(f"[🎉] اكتملت عملية دمج ملفات PDF: {merged_count} ملف مجمع.")
        self._auto_empty_after(roots, self.pdf_auto_empty_var)

    def worker_pdf_to_txt(self):
        roots = self._pdf_roots()
        if not roots:
            return

        self.log(f"[+] بدء استخراج النصوص من ملفات الـ PDF في {len(roots)} مجلد")
        converted = 0
        for pdf_path in self.iter_files(roots, recursive=self.pdf_recursive_var.get()):
            if self.stop_event.is_set():
                return
            if pdf_path.lower().endswith(".pdf"):
                txt_path = os.path.splitext(pdf_path)[0] + ".txt"
                try:
                    text_content = []
                    with fitz.open(pdf_path) as doc:
                        for page in doc:
                            text_content.append(page.get_text())
                    with open(txt_path, "w", encoding="utf-8") as out:
                        out.write("\n".join(text_content))
                    converted += 1
                except Exception as e:
                    self.log(f"[!] تعذر تحويل {os.path.basename(pdf_path)}: {e}")

        self.log(f"[✓] اكتمل استخراج النصوص: تم تحويل {converted} ملف PDF إلى TXT.")
        self._auto_empty_after(roots, self.pdf_auto_empty_var)

    # =========================================================================
    # 4. تبويب التنظيف وتسطيح المجلدات (Cleanup & Flattening)
    # =========================================================================
    def setup_cleanup_tab(self):
        desc = ttk.Label(
            self.tab_cleanup,
            text="أدوات صيانة المجلدات على عدة مجلدات معًا: سحب كافة الملفات المتشعبة إلى المجلد الرئيسي (تسطيح)، أو حذف المجلدات الفارغة المتداخلة.",
            wraplength=780
        )
        desc.pack(anchor="ne", pady=5)

        self.cleanup_picker = MultiFolderPicker(self.tab_cleanup, "المجلدات المطلوب تنظيفها معًا", self.log)
        self.cleanup_picker.pack(fill=tk.BOTH, expand=True, pady=8)

        cleanup_options = ttk.Frame(self.tab_cleanup)
        cleanup_options.pack(fill=tk.X, pady=5)

        self.cleanup_auto_empty_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            cleanup_options,
            text="حذف المجلدات الفارغة تلقائيًا بعد التسطيح",
            variable=self.cleanup_auto_empty_var
        ).pack(anchor="ne")

        actions_frame = ttk.Frame(self.tab_cleanup)
        actions_frame.pack(anchor="e", pady=10)

        ttk.Button(
            actions_frame,
            text="تسطيح المجلدات (سحب كل الملفات للخارج)",
            command=lambda: self.run_in_thread(self.worker_flatten)
        ).pack(side=tk.LEFT, padx=5)

        ttk.Button(
            actions_frame,
            text="حذف المجلدات الفرعية الفارغة",
            command=lambda: self.run_in_thread(self.worker_clean_empty)
        ).pack(side=tk.LEFT, padx=5)

    def worker_flatten(self):
        roots = [r for r in self.cleanup_picker.get_folders() if os.path.isdir(r)]
        if not roots:
            self.log("[-] يرجى إضافة مجلد واحد صالح على الأقل.")
            return
        self.active_roots = roots

        for target_dir in roots:
            if self.stop_event.is_set():
                return
            self.log(f"[+] بدء تسطيح المجلدات الفرعية إلى: {target_dir}")
            moved = 0
            for root, dirs, files in os.walk(target_dir):
                if self.stop_event.is_set():
                    return
                if root == target_dir:
                    continue
                for file in files:
                    src = os.path.join(root, file)
                    dest = os.path.join(target_dir, file)
                    if os.path.exists(dest):
                        base, ext = os.path.splitext(file)
                        dest = os.path.join(target_dir, f"{base}_{hashlib.md5(src.encode()).hexdigest()[:6]}{ext}")
                    try:
                        shutil.move(src, dest)
                        moved += 1
                    except Exception as e:
                        self.log(f"[!] خطأ في نقل {file}: {e}")
            self.log(f"[✓] تم تسطيح ونقل {moved} ملف بنجاح في: {target_dir}")
            if self.cleanup_auto_empty_var.get() and not self.stop_event.is_set():
                removed = self._delete_empty_dirs(target_dir)
                if removed:
                    self.log(f"[🧹] تم حذف {removed} مجلد فارغ بعد التسطيح.")

    def worker_clean_empty(self):
        roots = [r for r in self.cleanup_picker.get_folders() if os.path.isdir(r)]
        if not roots:
            self.log("[-] يرجى إضافة مجلد واحد صالح على الأقل.")
            return
        self.active_roots = roots

        self.log(f"[+] بدء فحص وحذف المجلدات الفارغة في {len(roots)} مجلد")
        total_deleted = 0
        for target_dir in roots:
            total_deleted += self._delete_empty_dirs(target_dir)
        self.log(f"[✓] تم حذف {total_deleted} مجلد فارغ في المجموع.")

    # =========================================================================
    # =========================================================================
    # 5. تبويب الفرز حسب قواعد مخصصة (Custom Rules Sorting)
    # =========================================================================
    def setup_rules_tab(self):
        desc = ttk.Label(
            self.tab_rules,
            text="أنشئ قواعد للفرز: كلمات مفتاحية في الاسم، امتدادات، أو أجزاء من المسار. تُطبَّق القواعد بالترتيب من الأعلى إلى الأسفل وأول قاعدة تطابق الملف تحدد مجلد الهدف.",
            wraplength=780
        )
        desc.pack(anchor="ne", pady=(5, 2))

        self.rules_picker = MultiFolderPicker(self.tab_rules, "المجلدات المطلوب فرزها معًا", self.log)
        self.rules_picker.pack(fill=tk.X, pady=4)

        rules_frame = ttk.LabelFrame(self.tab_rules, text="قواعد الفرز (بترتيب الأولوية)", padding=6)
        rules_frame.pack(fill=tk.X, pady=4)

        columns = ("rtype", "value", "target")
        self.rules_tree = ttk.Treeview(rules_frame, columns=columns, show="headings", height=4)
        self.rules_tree.heading("rtype", text="نوع القاعدة")
        self.rules_tree.heading("value", text="القيم (مفصولة بفواصل)")
        self.rules_tree.heading("target", text="مجلد الهدف")
        self.rules_tree.column("rtype", width=130, anchor="center")
        self.rules_tree.column("value", width=300)
        self.rules_tree.column("target", width=160)

        tree_side = ttk.Frame(rules_frame)
        tree_side.pack(side=tk.RIGHT, fill=tk.BOTH, expand=True, padx=(6, 0))
        self.rules_tree.pack(in_=tree_side, side=tk.TOP, fill=tk.BOTH, expand=True)

        toolbar = ttk.Frame(tree_side)
        toolbar.pack(side=tk.BOTTOM, fill=tk.X, pady=(4, 0))
        ttk.Button(toolbar, text="⬆️", width=3, command=lambda: self._move_rule(-1)).pack(side=tk.RIGHT, padx=1)
        ttk.Button(toolbar, text="⬇️", width=3, command=lambda: self._move_rule(1)).pack(side=tk.RIGHT, padx=1)
        ttk.Button(toolbar, text="🧹 تفريغ الكل",
                   command=lambda: self.rules_tree.delete(*self.rules_tree.get_children())).pack(side=tk.LEFT, padx=1)
        ttk.Button(toolbar, text="💾 حفظ (JSON)", command=self.save_rules_json).pack(side=tk.LEFT, padx=1)
        ttk.Button(toolbar, text="📂 استيراد (JSON)", command=self.load_rules_json).pack(side=tk.LEFT, padx=1)

        rule_editor = ttk.Frame(rules_frame)
        rule_editor.pack(side=tk.LEFT, fill=tk.Y, padx=(0, 6))

        self.rule_type_var = tk.StringVar(value=RULE_TYPES[0])
        ttk.Label(rule_editor, text="نوع القاعدة:").pack(anchor="e")
        ttk.Combobox(
            rule_editor,
            textvariable=self.rule_type_var,
            state="readonly",
            values=list(RULE_TYPES)
        ).pack(fill=tk.X, pady=(0, 4))

        ttk.Label(rule_editor, text="القيم (مفصولة بفواصل):").pack(anchor="e")
        self.rule_value_var = tk.StringVar()
        ttk.Entry(rule_editor, textvariable=self.rule_value_var).pack(fill=tk.X, pady=(0, 2))
        self.rule_value_hint = ttk.Label(rule_editor, text="مثال: عقد، هوية، حكم", foreground="#555")
        self.rule_value_hint.pack(anchor="e", pady=(0, 4))
        self.rule_type_var.trace_add("write", self._update_rule_value_hint)

        ttk.Label(rule_editor, text="مجلد الهدف:").pack(anchor="e")
        self.rule_target_var = tk.StringVar()
        ttk.Entry(rule_editor, textvariable=self.rule_target_var).pack(fill=tk.X, pady=(0, 4))

        add_row = ttk.Frame(rule_editor)
        add_row.pack(fill=tk.X)
        ttk.Button(add_row, text="➕ إضافة قاعدة", command=self.add_rule).pack(side=tk.RIGHT, padx=(0, 2))
        ttk.Button(add_row, text="🗑️ حذف المحددة", command=self.remove_selected_rule).pack(side=tk.LEFT, padx=(2, 0))

        rules_options = ttk.Frame(self.tab_rules)
        rules_options.pack(fill=tk.X, pady=(4, 0))

        ttk.Button(
            rules_options,
            text="🚀 بدء الفرز حسب القواعد المخصصة",
            command=lambda: self.run_in_thread(self.worker_rules_sort)
        ).pack(side=tk.LEFT, padx=4, pady=4)

        checks_row = ttk.Frame(rules_options)
        checks_row.pack(side=tk.RIGHT)

        self.rules_recursive_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            checks_row,
            text="تضمين المجلدات الفرعية",
            variable=self.rules_recursive_var
        ).pack(side=tk.RIGHT, padx=6)

        self.rules_auto_empty_var = tk.BooleanVar(value=True)
        ttk.Checkbutton(
            checks_row,
            text="حذف المجلدات الفارغة بعد الفرز",
            variable=self.rules_auto_empty_var
        ).pack(side=tk.RIGHT, padx=6)

        unmatched_row = ttk.Frame(rules_options)
        unmatched_row.pack(side=tk.RIGHT, padx=(0, 6))

        self.rules_unmatched_var = tk.StringVar(value=UNMATCHED_KEEP)
        ttk.Label(unmatched_row, text="غير المطابقة:").pack(side=tk.RIGHT)
        ttk.Combobox(
            unmatched_row,
            textvariable=self.rules_unmatched_var,
            state="readonly",
            values=[UNMATCHED_KEEP, UNMATCHED_OTHER],
            width=38
        ).pack(side=tk.RIGHT)

    def _update_rule_value_hint(self, *_args):
        rtype = self.rule_type_var.get()
        if rtype == "كلمات مفتاحية في الاسم":
            hint = "مثال: عقد، هوية، حكم"
        elif rtype == "امتدادات الملفات":
            hint = "مثال: pdf, docx, jpg"
        else:
            hint = "مثال: Downloads/2024, قسم الشؤون القانونية"
        self.rule_value_hint.configure(text=hint)

    def add_rule(self):
        rtype = self.rule_type_var.get()
        raw_value = self.rule_value_var.get().strip()
        target = self.rule_target_var.get().strip()
        if not raw_value:
            messagebox.showwarning("تنبيه", "يرجى إدخال قيم القاعدة قبل الإضافة.")
            return
        if not target:
            messagebox.showwarning("تنبيه", "يرجى إدخال اسم مجلد الهدف قبل الإضافة.")
            return
        self.rules_tree.insert("", tk.END, values=(rtype, raw_value, target))
        self.rule_value_var.set("")
        self.rule_target_var.set("")
        self.log(f"[+] تمت إضافة قاعدة: {rtype} -> {target}")

    def remove_selected_rule(self):
        for item in self.rules_tree.selection():
            self.rules_tree.delete(item)

    def _move_rule(self, offset):
        selection = self.rules_tree.selection()
        if not selection:
            return
        item = selection[0]
        index = self.rules_tree.index(item)
        new_index = index + offset
        if 0 <= new_index < len(self.rules_tree.get_children()):
            self.rules_tree.move(item, "", new_index)

    def _collect_rules(self):
        rules = []
        for item in self.rules_tree.get_children():
            rtype, raw_value, target = self.rules_tree.item(item, "values")
            raw_value = str(raw_value).strip()
            target = str(target).strip()
            rtype = str(rtype).strip()
            if rtype in RULE_TYPES and raw_value and target:
                rules.append((rtype, raw_value, target))
        return rules

    def _compile_rule(self, rtype, raw_value):
        tokens = [t.strip() for t in raw_value.replace("،", ",").split(",") if t.strip()]
        if rtype == "امتدادات الملفات":
            compiled = set()
            for tok in tokens:
                tok = tok.lower()
                if not tok.startswith("."):
                    tok = "." + tok
                compiled.add(tok)
            return compiled
        if rtype == "جزء من المسار":
            return [t.lower().replace("\\", "/") for t in tokens]
        return [t.lower() for t in tokens]

    def _rule_matches(self, rtype, compiled, src):
        if rtype == "امتدادات الملفات":
            return os.path.splitext(src)[1].lower() in compiled
        if rtype == "جزء من المسار":
            norm = src.replace("\\", "/").lower()
            return any(frag in norm for frag in compiled)
        name = os.path.basename(src).lower()
        return any(k in name for k in compiled)

    def save_rules_json(self):
        rules = self._collect_rules()
        if not rules:
            messagebox.showwarning("تنبيه", "لا توجد قواعد لحفظها.")
            return
        path = filedialog.asksaveasfilename(
            title="حفظ القواعد",
            defaultextension=".json",
            filetypes=[("JSON", "*.json")]
        )
        if not path:
            return
        data = [{"type": rtype, "value": raw_value, "target": target} for rtype, raw_value, target in rules]
        try:
            with open(path, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False, indent=2)
            self.log(f"[✓] تم حفظ {len(rules)} قاعدة في: {path}")
        except Exception as e:
            messagebox.showerror("خطأ", f"تعذر حفظ القواعد: {e}")

    def load_rules_json(self):
        path = filedialog.askopenfilename(
            title="استيراد القواعد",
            filetypes=[("JSON", "*.json")]
        )
        if not path:
            return
        try:
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
        except Exception as e:
            messagebox.showerror("خطأ", f"تعذر استيراد القواعد: {e}")
            return
        imported = 0
        for entry in data if isinstance(data, list) else []:
            rtype = str(entry.get("type", "")).strip()
            raw_value = str(entry.get("value", "")).strip()
            target = str(entry.get("target", "")).strip()
            if rtype in RULE_TYPES and raw_value and target:
                self.rules_tree.insert("", tk.END, values=(rtype, raw_value, target))
                imported += 1
        self.log(f"[✓] تم استيراد {imported} قاعدة من: {path}")

    def worker_rules_sort(self):
        roots = [r for r in self.rules_picker.get_folders() if os.path.isdir(r)]
        if not roots:
            self.log("[-] يرجى إضافة مجلد واحد صالح على الأقل.")
            return
        raw_rules = self._collect_rules()
        if not raw_rules:
            self.log("[-] لا توجد قواعد. أضف قاعدة واحدة على الأقل قبل بدء الفرز.")
            return

        rules = [(rtype, self._compile_rule(rtype, raw_value), target) for rtype, raw_value, target in raw_rules]
        self.active_roots = roots
        recursive = self.rules_recursive_var.get()
        move_unmatched = self.rules_unmatched_var.get() == UNMATCHED_OTHER

        self.log(f"[+] بدء الفرز وفق {len(rules)} قاعدة مخصصة عبر {len(roots)} مجلد:")
        for rtype, _, target in rules:
            self.log(f"    • {rtype} -> {target}")

        for target_dir in roots:
            if self.stop_event.is_set():
                return
            self.log(f"[+] بدء الفرز في: {target_dir}")

            try:
                with os.scandir(target_dir):
                    pass
            except OSError as e:
                self.log(f"[!] لا يمكن قراءة المجلد {target_dir}: {e}")
                self.log("    على macOS: امنح التطبيق صلاحية الوصول من System Settings > Privacy & Security > Files and Folders (أو Full Disk Access)، ثم أعد المحاولة.")
                continue

            if recursive:
                file_entries = list(self.iter_files([target_dir], recursive=True))
            else:
                try:
                    file_entries = [e.path for e in os.scandir(target_dir)
                                    if e.is_file(follow_symlinks=False) and not e.is_symlink()]
                except OSError as e:
                    self.log(f"[!] تعذر فتح {target_dir}: {e}")
                    continue

            if not file_entries:
                self.log(f"[!] لم يتم العثور على أي ملفات في: {target_dir} (تحقق من الصلاحيات أو من خيار تضمين المجلدات الفرعية)")
                continue

            dest_dirs = {}

            def ensure_dest(name):
                if name not in dest_dirs:
                    d = os.path.normpath(os.path.join(target_dir, name))
                    os.makedirs(d, exist_ok=True)
                    dest_dirs[name] = d
                return dest_dirs[name]

            other_dir = None
            if move_unmatched:
                try:
                    other_dir = ensure_dest("Other_Files")
                except OSError as e:
                    self.log(f"[!] تعذر إنشاء مجلد Other_Files: {e}")
            moved_count = 0

            for src in file_entries:
                if self.stop_event.is_set():
                    return
                parent = os.path.dirname(src)
                if parent in dest_dirs.values():
                    continue

                matched_dest = None
                for rtype, compiled, target_name in rules:
                    if self._rule_matches(rtype, compiled, src):
                        try:
                            matched_dest = ensure_dest(target_name)
                        except OSError as e:
                            self.log(f"[!] تعذر إنشاء مجلد الهدف '{target_name}': {e}")
                            matched_dest = None
                        break

                if matched_dest is None:
                    if other_dir is None:
                        continue
                    matched_dest = other_dir

                if matched_dest is None:
                    continue

                if parent == matched_dest:
                    continue

                item = os.path.basename(src)
                dest = os.path.join(matched_dest, item)
                if os.path.exists(dest):
                    base, ext2 = os.path.splitext(item)
                    dest = os.path.join(matched_dest, f"{base}_{hashlib.md5(src.encode()).hexdigest()[:6]}{ext2}")

                try:
                    shutil.move(src, dest)
                    moved_count += 1
                except Exception as e:
                    self.log(f"[!] خطأ في نقل {item}: {e}")

            self.log(f"[✓] تم فرز {moved_count} ملف وفق القواعد في: {target_dir}")

            if self.rules_auto_empty_var.get() and not self.stop_event.is_set():
                removed = self._delete_empty_dirs(target_dir, keep=dest_dirs.values())
                if removed:
                    self.log(f"[🧹] تم حذف {removed} مجلد فارغ بعد الفرز في: {target_dir}")


if __name__ == "__main__":
    app = DataEngineeringApp()
    app.mainloop()