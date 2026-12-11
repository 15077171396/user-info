/** 后端分页响应结构，records 为当前页数据 */
export interface PageResult<T> {
  pageNum: number
  pageSize: number
  total: number
  pages: number
  records: T[]
}
