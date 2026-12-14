package org.yangdai.kori.presentation.util

object Constants {
    const val DEEP_LINK = "korinote://screen"
    const val APP_VERSION = "1.4.0"

    object Preferences {
        const val FOLDER_SORT_TYPE = "folder_sort_type"
        const val NOTE_SORT_TYPE = "note_sort_type"
        const val SEARCH_HISTORY = "search_history"
        const val RECENT_FILES = "recent_files"

        const val APP_THEME = "app_theme"
        const val APP_COLOR = "app_color"
        const val APP_PALETTE_STYLE = "app_palette_style"
        const val CUSTOM_SEED_COLOR = "custom_seed_color"
        const val PIN_COLOR_MODE = "pin_color_mode"
        const val SUB_FOLDER_PILL_COLOR_MODE = "sub_folder_pill_color_mode"
        const val SUB_FOLDER_PILL_FIXED_COLOR = "sub_folder_pill_fixed_color"
        const val IS_APP_IN_AMOLED_MODE = "is_app_in_amoled_mode"
        const val FONT_SIZE = "font_size"
        const val FONT_FAMILY = "font_family"
        const val CUSTOM_FONT_PATH = "custom_font_path"
        const val CUSTOM_FONT_NAME = "custom_font_name"
        const val SCROLLBAR_HAPTIC_ENABLED = "scrollbar_haptic_enabled"
        const val SUB_FOLDER_BAR_ANIMATION_MODE = "sub_folder_bar_animation_mode"
        const val APP_MOTION_STYLE = "app_motion_style"
        const val APP_MOTION_SPEED = "app_motion_speed"
        const val PREDICTIVE_BACK_ENABLED = "predictive_back_enabled"

        const val IS_SCREEN_PROTECTED = "is_screen_protected"
        const val PASSWORD = "password"
        const val IS_CREATING_PASSWORD = "is_creating_password"
        const val IS_BIOMETRIC_ENABLED = "is_biometric_enabled"
        const val KEEP_SCREEN_ON = "keep_screen_on"

        const val SHOW_LINE_NUMBER = "show_line_number"
        const val IS_LINTING_ENABLED = "is_markdown_lint_enabled"
        const val IS_DEFAULT_READING_VIEW = "is_default_reading_view"
        const val EDITOR_WEIGHT = "default_editor_weight"
        const val SYNTAX_HIGHLIGHTING = "syntax_highlighting"
        const val RICH_EDITOR_TOOLBAR_CONFIG = "rich_editor_toolbar_config"
        const val MARKDOWN_EDITOR_TOOLBAR_CONFIG = "markdown_editor_toolbar_config"
        const val DEFAULT_NOTE_TYPE = "default_note_type"

        const val DATE_FORMATTER = "date_formatter"
        const val TIME_FORMATTER = "time_formatter"

        const val CARD_SIZE = "card_size"
        const val CLIP_OVERFLOW_TEXT = "clip_overflow_text"

        // Cloud sync shared & WebDAV preferences (WebDAV keys kept for backward compatibility)
        const val CLOUD_SYNC_PROVIDER = "cloud_sync_provider"
        const val WEBDAV_ENABLED = "webdav_enabled"
        const val WEBDAV_SERVER_URL = "webdav_server_url"
        const val WEBDAV_REMOTE_DIR = "webdav_remote_dir"
        const val WEBDAV_USERNAME = "webdav_username"
        const val WEBDAV_PASSWORD_ENC = "webdav_password_enc"
        const val WEBDAV_AUTO_SYNC = "webdav_auto_sync"
        const val WEBDAV_WIFI_ONLY = "webdav_wifi_only"
        const val WEBDAV_DEVICE_ID = "webdav_device_id"
        const val WEBDAV_LAST_SYNC_TIME = "webdav_last_sync_time"
        const val WEBDAV_LAST_SYNC_SUMMARY = "webdav_last_sync_summary"

        // GitHub sync preferences
        const val GITHUB_REPOSITORY = "github_sync_repository"
        const val GITHUB_BRANCH = "github_sync_branch"
        const val GITHUB_REMOTE_DIR = "github_sync_remote_dir"
        const val GITHUB_TOKEN_ENC = "github_sync_token_enc"
        const val GITHUB_LAST_SYNC_TIME = "github_last_sync_time"
        const val GITHUB_LAST_SYNC_SUMMARY = "github_last_sync_summary"

        // OneDrive sync preferences
        const val ONEDRIVE_CLIENT_ID = "onedrive_sync_client_id"
        const val ONEDRIVE_REMOTE_DIR = "onedrive_sync_remote_dir"
        const val ONEDRIVE_ACCOUNT_EMAIL = "onedrive_sync_account_email"
        const val ONEDRIVE_ACCESS_TOKEN_ENC = "onedrive_sync_access_token_enc"
        const val ONEDRIVE_REFRESH_TOKEN_ENC = "onedrive_sync_refresh_token_enc"
        const val ONEDRIVE_TOKEN_EXPIRES_AT = "onedrive_sync_token_expires_at"
        const val ONEDRIVE_LAST_SYNC_TIME = "onedrive_last_sync_time"
        const val ONEDRIVE_LAST_SYNC_SUMMARY = "onedrive_last_sync_summary"
    }
}

val SampleTodoNote = """
    2025-01-01 Document +TodoTxt task format
    (A) 2025-06-01 Call Mom @Phone +Family
    (A) Schedule annual checkup +Health
    (B) Outline chapter 5 +Novel @Computer
    (C) Add cover sheets @Office +TPSReports
    Plan backyard herb garden @Home
    Pick up phone @MediaMarkt
    Research self-publishing services +Novel @Computer
    x Try KoriNote rich-text editor @Phone
    x 2025-03-02 2025-03-01 Review Tim's pull request +TodoTxtTouch @github
""".trimIndent()

val SampleMarkdownNote = $$"""
    Markdown Syntax Guide
    ===
    
    - [Headings](#headings)  
    - [Text Formatting](#text-formatting)  
    - [Lists](#lists)  
    - [Links](#links)  
    - [Images](#images)  
    - [Blockquotes](#blockquotes)  
    - [Code](#code)  
    - [Math Expressions](#math-expressions)  
    - [Diagrams with Mermaid](#diagrams-with-mermaid)  
    - [Tables](#tables)  
    - [Horizontal Rule](#horizontal-rule)  
    - [HTML in Markdown](#html-in-markdown)

    ## Headings

    ```
    # Heading 1
    ## Heading 2
    ### Heading 3
    #### Heading 4
    ##### Heading 5
    ###### Heading 6
    ```

    ## Basic Text Formatting

    **Bold** or __bold__
    
    _Italic_ or *italic*
    
    ***Bold and Italic*** or ___Bold and Italic___
    
    ~~Strikethrough~~ & <ins>Underline</ins> & <mark>Highlight</mark>

    ## Lists

    ### Unordered Lists

    * Item 1
    * Item 2
        + Nested item 2.1
        + Nested item 2.2
            - Deeply nested item
    * Item 3

    ### Ordered Lists

    1. First item
    2. Second item
        1. Nested numbered item
        2. Another nested item
    3. Third item

    ### Task Lists

    - [x] Completed task
    - [ ] Incomplete task
    - [ ] Another task
        - [x] Nested completed subtask
        - [ ] Nested incomplete subtask
    - [x] One more completed task

    ## Links
    
    [YangDai2003/Kori (Upstream)](https://github.com/YangDai2003/Kori)
    
    [TipTap Editor](https://tiptap.dev)
    
    ## Images

    ![Kotlin](https://kotlinlang.org/docs/images/mascot-in-action.png)

    ## Blockquotes

    > This is a blockquote
    >
    > It can span multiple lines
    >
    > > Nested blockquotes are also possible
    
    ### Github Alerts
    
    > [!NOTE]
    > This is a note block.
    
    > [!TIP]
    > This is a tip block.
    
    > [!WARNING]
    > This is a warning block.
    
    > [!IMPORTANT]
    > This is an important block.
    
    > [!CAUTION]
    > This is a caution block.

    ## Code

    Inline `code` with backticks

    ```c
    #include <stdio.h>

    int main() {
        printf("Hello, world!\n");
        return 0;
    }
    ```

    ## Math Expressions

    ### Inline Math

    Einstein's equation: $E = mc^2$

    The quadratic formula: $x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}$

    ### Math Blocks

    $$
    X = \begin{bmatrix}
    x_{11}&x_{12}&\cdots&x_{1d}&1\\
    x_{21}&x_{22}&\cdots&x_{2d}&1\\
    \vdots&\vdots&\ddots&\vdots&\vdots\\
    x_{n1}&x_{n2}&\cdots&x_{nd}&1\\
    \end{bmatrix}
    $$

    ## Diagrams with Mermaid

    Here is one mermaid diagram:
    <pre class="mermaid">
    graph LR
        A[Square Rect] -- Link text --> B((Circle))
        A --> C(Round Rect)
        B --> D{Rhombus}
        C --> D
    </pre>

    And here is another:
    <pre class="mermaid">
    sequenceDiagram
        participant Alice
        participant Bob
        Alice->>John: Hello John, how are you?
        loop HealthCheck
            John->>John: Fight against hypochondria
        end
        Note right of John: Rational thoughts&lt;br/>prevail...
        John-->>Alice: Great!
        John->>Bob: How about you?
        Bob-->>John: Jolly good!
    </pre>

    ## Tables

    |Header 1|Header 2|Header 3|
    |--------|--------|--------|
    | Cell 1 | Cell 2 | Cell 3 |
    | Cell 4 | Cell 5 | Cell 6 |
    | Cell 7 | Cell 8 | Cell 9 |

    ### Table Alignment

    | Left-aligned | Center-aligned | Right-aligned |
    |:------|:--------:|-------:|
    | Left  |  Center  |  Right |
    | Left  |  Center  |  Right |

    ## Horizontal Rule

    ---

    or

    ***

    or

    ___

    ## HTML in Markdown

    Markdown supports HTML tags when you need more control over formatting:

    <div style="color: red; text-align: center;">
      <p>This text is red and centered using HTML.</p>
    </div>

    <details>
      <summary>Click to expand!</summary>
    This content is hidden by default but can be expanded by clicking.
    </details>
""".trimIndent()